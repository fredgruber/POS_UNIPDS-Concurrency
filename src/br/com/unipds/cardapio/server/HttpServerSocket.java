package br.com.unipds.cardapio.server;

import br.com.unipds.cardapio.database.Database;
import br.com.unipds.cardapio.json.JsonUtil;
import br.com.unipds.cardapio.model.ItemCardapio;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class HttpServerSocket {

    private static final int MAX_HEADER_BYTES = 64 * 1024;
    private static final int MAX_BODY_BYTES = 1024 * 1024;

    private final int port;
    private final Database database;
    private volatile boolean running = false;
    private ServerSocket serverSocket;

    public HttpServerSocket(int port, Database database) {
        this.port = port;
        this.database = database;
    }

    public void start() throws IOException {
        try (ServerSocket server = new ServerSocket(port);
             ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            this.serverSocket = server;
            this.running = true;

            System.out.println("Servidor HTTP com Socket iniciado na porta " + port);
            System.out.println("Endpoints disponíveis:");
            System.out.println("  GET    http://localhost:" + port + "/itens-cardapio");
            System.out.println("  GET    http://localhost:" + port + "/itens-cardapio/total");
            System.out.println("  POST   http://localhost:" + port + "/itens-cardapio");
            System.out.println("  DELETE http://localhost:" + port + "/itens-cardapio/apagar");
            System.out.println("  PATCH  http://localhost:" + port + "/itens-cardapio/alterar-preco");

            while (running) {
                try {
                    Socket clientSocket = server.accept();
                    executor.submit(() -> handleConnection(clientSocket));
                } catch (SocketException e) {
                    if (running) {
                        System.err.println("Erro no socket do servidor: " + e.getMessage());
                    }
                }
            }
        }
    }

    public void stop() throws IOException {
        running = false;
        if (serverSocket != null && !serverSocket.isClosed()) {
            serverSocket.close();
        }
    }

    private void handleConnection(Socket socket) {
        try (socket) {
            socket.setSoTimeout(10_000);
            InputStream in = socket.getInputStream();
            OutputStream out = socket.getOutputStream();

            try {
                HttpRequest request = readRequest(in, out);
                if (request == null) {
                    return;
                }

                HttpResponse response = route(request);
                writeResponse(out, response);
                System.out.printf("[%s] %s %s -> %d%n",
                        Thread.currentThread(), request.method(), request.path(), response.status());
            } catch (IllegalArgumentException e) {
                HttpResponse badRequest = new HttpResponse(400, "Bad Request", JsonUtil.erroToJson(e.getMessage()));
                writeResponse(out, badRequest);
                System.out.printf("[%s] Requisição inválida -> 400 (%s)%n",
                        Thread.currentThread(), e.getMessage());
            } catch (Exception e) {
                System.err.println("Erro ao processar requisição: " + e.getMessage());
                HttpResponse serverError = new HttpResponse(500, "Internal Server Error",
                        JsonUtil.erroToJson("Erro interno no servidor."));
                writeResponse(out, serverError);
            }
        } catch (IOException e) {
            System.err.println("Erro de I/O na conexão: " + e.getMessage());
        }
    }

    private HttpResponse route(HttpRequest request) {
        String path = normalizePath(request.path());
        String method = request.method();

        return switch (path) {
            case "/itens-cardapio" -> switch (method) {
                case "GET" -> {
                    List<ItemCardapio> itens = database.listarTodos();
                    yield new HttpResponse(200, "OK", JsonUtil.toJson(itens));
                }
                case "POST" -> {
                    ItemCardapio novoItem = JsonUtil.parseItemCardapio(request.body());
                    ItemCardapio salvo = database.adicionar(novoItem);
                    yield new HttpResponse(201, "Created", JsonUtil.toJson(salvo));
                }
                default -> new HttpResponse(405, "Method Not Allowed",
                        JsonUtil.erroToJson("Método não permitido para " + path + ". Use GET ou POST."));
            };
            case "/itens-cardapio/total" -> {
                if ("GET".equals(method)) {
                    int total = database.totalItens();
                    yield new HttpResponse(200, "OK", JsonUtil.totalToJson(total));
                }
                yield new HttpResponse(405, "Method Not Allowed",
                        JsonUtil.erroToJson("Método não permitido para " + path + ". Use GET."));
            }
            case "/itens-cardapio/apagar" -> {
                if ("DELETE".equals(method)) {
                    Long id = JsonUtil.parseId(request.body());
                    yield database.removerPorId(id)
                            .map(removido -> new HttpResponse(200, "OK", JsonUtil.itemApagadoToJson(removido)))
                            .orElseGet(() -> new HttpResponse(404, "Not Found",
                                    JsonUtil.erroToJson("Item não encontrado para o id: " + id)));
                }
                yield new HttpResponse(405, "Method Not Allowed",
                        JsonUtil.erroToJson("Método não permitido para " + path + ". Use DELETE."));
            }
            case "/itens-cardapio/alterar-preco" -> {
                if ("PATCH".equals(method)) {
                    JsonUtil.AlteracaoPreco alteracao = JsonUtil.parseAlteracaoPreco(request.body());
                    yield database.alterarPreco(alteracao.id(), alteracao.preco())
                            .map(atualizado -> new HttpResponse(200, "OK", JsonUtil.itemPrecoAlteradoToJson(atualizado)))
                            .orElseGet(() -> new HttpResponse(404, "Not Found",
                                    JsonUtil.erroToJson("Item não encontrado para o id: " + alteracao.id())));
                }
                yield new HttpResponse(405, "Method Not Allowed",
                        JsonUtil.erroToJson("Método não permitido para " + path + ". Use PATCH."));
            }
            default -> new HttpResponse(404, "Not Found",
                    JsonUtil.erroToJson("Endpoint não encontrado: " + method + " " + path));
        };
    }

    private String normalizePath(String rawPath) {
        int queryIdx = rawPath.indexOf('?');
        String cleanPath = (queryIdx >= 0) ? rawPath.substring(0, queryIdx) : rawPath;
        if (cleanPath.length() > 1 && cleanPath.endsWith("/")) {
            cleanPath = cleanPath.substring(0, cleanPath.length() - 1);
        }
        return cleanPath;
    }

    private HttpRequest readRequest(InputStream in, OutputStream out) throws IOException {
        ByteArrayOutputStream headerBuffer = new ByteArrayOutputStream();
        byte[] chunk = new byte[1024];
        int headerEndIndex = -1;
        int delimiterLength = 0;

        while (headerBuffer.size() < MAX_HEADER_BYTES) {
            int bytesRead = in.read(chunk);
            if (bytesRead == -1) {
                break;
            }
            headerBuffer.write(chunk, 0, bytesRead);
            byte[] current = headerBuffer.toByteArray();

            headerEndIndex = indexOfCrlfCrlf(current);
            if (headerEndIndex >= 0) {
                delimiterLength = 4;
                break;
            }
            headerEndIndex = indexOfLfLf(current);
            if (headerEndIndex >= 0) {
                delimiterLength = 2;
                break;
            }
        }

        if (headerBuffer.size() == 0) {
            return null;
        }
        if (headerEndIndex < 0) {
            throw new IllegalArgumentException("Cabeçalho HTTP inválido ou muito grande.");
        }

        byte[] allReadBytes = headerBuffer.toByteArray();
        String headerSection = new String(allReadBytes, 0, headerEndIndex, StandardCharsets.ISO_8859_1);
        String[] lines = headerSection.split("\\r?\\n");
        if (lines.length == 0 || lines[0].isBlank()) {
            throw new IllegalArgumentException("Linha de requisição HTTP ausente.");
        }

        String[] requestLineParts = lines[0].trim().split("\\s+");
        if (requestLineParts.length < 2) {
            throw new IllegalArgumentException("Linha de requisição HTTP inválida: " + lines[0]);
        }

        String method = requestLineParts[0].toUpperCase(Locale.ROOT);
        String path = requestLineParts[1];

        Map<String, String> headers = new HashMap<>();
        for (int i = 1; i < lines.length; i++) {
            String line = lines[i];
            int colon = line.indexOf(':');
            if (colon > 0) {
                String name = line.substring(0, colon).trim().toLowerCase(Locale.ROOT);
                String value = line.substring(colon + 1).trim();
                headers.put(name, value);
            }
        }

        if ("100-continue".equalsIgnoreCase(headers.get("expect"))) {
            out.write("HTTP/1.1 100 Continue\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
            out.flush();
        }

        int contentLength = 0;
        String contentLengthHeader = headers.get("content-length");
        if (contentLengthHeader != null) {
            try {
                contentLength = Integer.parseInt(contentLengthHeader);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Header Content-Length inválido.");
            }
            if (contentLength < 0 || contentLength > MAX_BODY_BYTES) {
                throw new IllegalArgumentException("Content-Length fora do limite permitido.");
            }
        }

        int bodyStart = headerEndIndex + delimiterLength;
        int alreadyReadBodyBytes = allReadBytes.length - bodyStart;

        ByteArrayOutputStream bodyStream = new ByteArrayOutputStream(contentLength);
        if (alreadyReadBodyBytes > 0 && contentLength > 0) {
            int toCopy = Math.min(alreadyReadBodyBytes, contentLength);
            bodyStream.write(allReadBytes, bodyStart, toCopy);
        }

        while (bodyStream.size() < contentLength) {
            int remaining = contentLength - bodyStream.size();
            int read = in.read(chunk, 0, Math.min(chunk.length, remaining));
            if (read == -1) {
                throw new IllegalArgumentException("Corpo da requisição truncado.");
            }
            bodyStream.write(chunk, 0, read);
        }

        String body = bodyStream.toString(StandardCharsets.UTF_8);
        return new HttpRequest(method, path, headers, body);
    }

    private void writeResponse(OutputStream out, HttpResponse response) throws IOException {
        byte[] bodyBytes = response.body().getBytes(StandardCharsets.UTF_8);
        String headers = "HTTP/1.1 " + response.status() + " " + response.reasonPhrase() + "\r\n"
                + "Content-Type: application/json; charset=UTF-8\r\n"
                + "Content-Length: " + bodyBytes.length + "\r\n"
                + "Connection: close\r\n"
                + "\r\n";

        out.write(headers.getBytes(StandardCharsets.US_ASCII));
        out.write(bodyBytes);
        out.flush();
    }

    private static int indexOfCrlfCrlf(byte[] data) {
        for (int i = 0; i <= data.length - 4; i++) {
            if (data[i] == '\r' && data[i + 1] == '\n' && data[i + 2] == '\r' && data[i + 3] == '\n') {
                return i;
            }
        }
        return -1;
    }

    private static int indexOfLfLf(byte[] data) {
        for (int i = 0; i <= data.length - 2; i++) {
            if (data[i] == '\n' && data[i + 1] == '\n') {
                return i;
            }
        }
        return -1;
    }

    private record HttpRequest(String method, String path, Map<String, String> headers, String body) {
    }

    private record HttpResponse(int status, String reasonPhrase, String body) {
    }
}
