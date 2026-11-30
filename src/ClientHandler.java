import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.security.GeneralSecurityException;
public class ClientHandler implements Runnable {
    private final Socket socket;
    private PrintWriter out;
    private String username;
    private final AccountStore accountStore;

    public ClientHandler(Socket socket, AccountStore accountStore) {
        this.socket = socket;
        this.accountStore = accountStore;
    }

    @Override
    public void run() {
        try (
            BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            PrintWriter writer = new PrintWriter(socket.getOutputStream(), true)
        ) {
            String requestedUsername = in.readLine();
            String password = in.readLine();
            if (requestedUsername == null || password == null || !accountStore.verify(requestedUsername.trim(), password)) {
                writer.println("AUTH_FAIL");
                return;
            }

            this.username = requestedUsername.trim();
            this.out = writer;
            writer.println("AUTH_OK");
            ChatServer.addClient(this);

            ChatServer.broadcast("[Server]: " + username + " joined the chat.");

            String message;
            while ((message = in.readLine()) != null) {
                if (!message.isBlank()) {
                    ChatServer.broadcast(username + ": " + message);
                }
            }
        } catch (GeneralSecurityException e) {
            System.err.println("[Server]: Password verification failed internally.");
        } catch (IOException e) {
            System.out.println("[Server]: Connection lost with " + (username != null ? username : "a client") + ".");
        } finally {
            ChatServer.removeClient(this);
            if (username != null) {
                ChatServer.broadcast("[Server]: " + username + " left the chat.");
            }
            try {
                socket.close();
            } catch (IOException ignored) {
            }
        }
    }

    public void sendMessage(String message) {
        if (out != null) {
            out.println(message);
        }
    }
}
