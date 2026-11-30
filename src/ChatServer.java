import java.nio.file.Path;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import javax.net.ssl.SSLServerSocket;
import javax.net.ssl.SSLServerSocketFactory;
import javax.net.ssl.SSLSocket;
public class ChatServer {
    private static final int PORT = 8888;
    private static final List<ClientHandler> clients = new CopyOnWriteArrayList<>();

    public static void main(String[] args) {
        System.setProperty("javax.net.ssl.keyStore", "certs/serverkeystore.jks");
        System.setProperty("javax.net.ssl.keyStorePassword", "password123");

        System.out.println("Secure ChatServer (SSL/TLS) starting on port " + PORT + "...");
        SSLServerSocketFactory ssf = (SSLServerSocketFactory) SSLServerSocketFactory.getDefault();

        try (SSLServerSocket serverSocket = (SSLServerSocket) ssf.createServerSocket(PORT)) {
            AccountStore accountStore = new AccountStore(Path.of("accounts.txt"));
            System.out.println("Server is listening for encrypted connections.");
            while (true) {
                SSLSocket clientSocket = (SSLSocket) serverSocket.accept();
                try {
                    clientSocket.startHandshake();
                    ClientHandler handler = new ClientHandler(clientSocket, accountStore);
                    new Thread(handler).start();
                } catch (IOException e) {
                    System.err.println("[Server]: Rejected connection (TLS handshake failed): " + e.getMessage());
                    clientSocket.close();
                }
            }
        } catch (IOException e) {
            System.err.println("Server error: " + e.getMessage());
        }
    }

    public static void broadcast(String message) {
        System.out.println(message);
        for (ClientHandler client : clients) {
            client.sendMessage(message);
        }
    }

    public static void addClient(ClientHandler client) {
        clients.add(client);
    }
    public static void removeClient(ClientHandler client) {
        clients.remove(client);
    }
}