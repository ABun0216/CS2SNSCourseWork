import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.util.Scanner;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

public class ChatClient {
    private static final String DEFAULT_HOST = "127.0.0.1";
    private static final int PORT = 8888;

    public static void main(String[] args) {
        System.setProperty("javax.net.ssl.trustStore", "certs/clienttruststore.jks");
        System.setProperty("javax.net.ssl.trustStorePassword", "password123");

        String serverHost = (args.length > 0) ? args[0] : DEFAULT_HOST;
        SSLSocketFactory sf = (SSLSocketFactory) SSLSocketFactory.getDefault();

        try (
            SSLSocket socket = (SSLSocket) sf.createSocket(serverHost, PORT);
            PrintWriter out = new PrintWriter(socket.getOutputStream(), true);
            BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            Scanner scanner = new Scanner(System.in)
        ) {
            socket.startHandshake();
            System.out.println("TLS handshake succeeded. Active cipher: " + socket.getSession().getCipherSuite());

            System.out.print("Enter your username: ");
            String username = scanner.nextLine().trim();
            out.println(username);
            System.out.print("Enter your password: ");
            out.println(scanner.nextLine());

            if (!"AUTH_OK".equals(in.readLine())) {
                System.out.println("Login failed or the server closed the connection.");
                return;
            }
            Thread readerThread = new Thread(() -> {
                try {
                    String serverMessage;
                    while ((serverMessage = in.readLine()) != null) {
                        System.out.println(serverMessage);
                    }
                } catch (IOException e) {
                    System.out.println("Disconnected from server.");
                }
            });
            readerThread.setDaemon(true);
            readerThread.start();

            System.out.println("Connected securely! Type your message and press Enter (type /quit to exit):");
            while (scanner.hasNextLine()) {
                String input = scanner.nextLine();
                if ("/quit".equalsIgnoreCase(input.trim())) {
                    break;
                }
                out.println(input);
            }
        } catch (IOException e) {
            System.err.println("Secure connection error: " + e.getMessage());
        }
    }
}