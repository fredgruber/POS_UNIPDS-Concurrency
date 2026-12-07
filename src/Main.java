import br.com.unipds.cardapio.database.Database;
import br.com.unipds.cardapio.server.HttpServerSocket;

import java.io.IOException;

public class Main {

    private static final int DEFAULT_PORT = 8080;

    public static void main(String[] args) throws IOException {
        int port = DEFAULT_PORT;
        if (args.length > 0) {
            port = Integer.parseInt(args[0]);
        }

        Database database = new Database();
        HttpServerSocket server = new HttpServerSocket(port, database);
        server.start();
    }
}
