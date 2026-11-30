import java.io.Console;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

public final class AccountStore {
    // Account creation and login use the same PBKDF2 settings.
    private static final int SALT_BYTES = 16;
    private static final int ITERATIONS = 600_000;
    private static final int HASH_BITS = 256;

    private record Account(byte[] salt, byte[] hash) {}

    private final Map<String, Account> accounts;

    public AccountStore(Path file) throws IOException {
        Map<String, Account> loadedAccounts = new HashMap<>();
        int lineNumber = 0;

        // Format the username as username:base64Salt:base64Hash.
        for (String line : Files.readAllLines(file)) {
            lineNumber++;
            if (line.isBlank()) {
                continue;
            }

            String[] fields = line.split(":", -1);
            if (fields.length != 3 || !validUsername(fields[0])) {
                throw new IOException("Invalid account record on line " + lineNumber);
            }

            byte[] salt;
            byte[] hash;
            try {
                salt = Base64.getDecoder().decode(fields[1]);
                hash = Base64.getDecoder().decode(fields[2]);
            } catch (IllegalArgumentException e) {
                throw new IOException("Invalid Base64 on line " + lineNumber, e);
            }

            if (salt.length != SALT_BYTES || hash.length != HASH_BITS / Byte.SIZE) {
                throw new IOException("Invalid salt or hash length on line " + lineNumber);
            }

            if (loadedAccounts.putIfAbsent(fields[0], new Account(salt, hash)) != null) {
                throw new IOException("Duplicate username on line " + lineNumber);
            }
        }

        // Client handlers can share the account map because it is read-only after loading.
        accounts = Map.copyOf(loadedAccounts);
    }

    public boolean verify(String username, String password) throws GeneralSecurityException {
        if (username == null || password == null || password.isBlank()) {
            return false;
        }

        Account account = accounts.get(username);
        if (account == null) {
            return false;
        }

        // Hash the submitted password using the account's original salt.
        char[] passwordChars = password.toCharArray();
        try {
            byte[] candidateHash = deriveHash(passwordChars, account.salt());
            return MessageDigest.isEqual(candidateHash, account.hash());
        } finally {
            Arrays.fill(passwordChars, '\0');
        }
    }

    private static byte[] deriveHash(char[] password, byte[] salt)
            throws GeneralSecurityException {
        PBEKeySpec spec = new PBEKeySpec(password, salt, ITERATIONS, HASH_BITS);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(spec)
                    .getEncoded();
        } finally {
            // PBEKeySpec keeps its own copy of the password.
            spec.clearPassword();
        }
    }

    private static boolean validUsername(String username) {
        return username.matches("[A-Za-z0-9_]{1,32}");
    }

    // Run this setup command once per account and copy its output into accounts.txt.
    public static void main(String[] args) throws GeneralSecurityException {
        if (args.length != 1 || !validUsername(args[0])) {
            System.err.println("Usage: java AccountStore <username>");
            return;
        }

        Console console = System.console();
        if (console == null) {
            System.err.println("Run this command from a PowerShell terminal.");
            return;
        }

        // readPassword keeps typed characters off the screen.
        char[] password = console.readPassword("New password for %s: ", args[0]);
        if (password == null) {
            return;
        }

        try {
            boolean hasNonWhitespace = false;
            for (char character : password) {
                if (!Character.isWhitespace(character)) {
                    hasNonWhitespace = true;
                    break;
                }
            }
            if (!hasNonWhitespace) {
                System.err.println("Enter a password containing a non-whitespace character.");
                return;
            }

            // A fresh salt gives each account a different hash even if passwords match.
            byte[] salt = new byte[SALT_BYTES];
            new SecureRandom().nextBytes(salt);
            byte[] hash = deriveHash(password, salt);
            Base64.Encoder encoder = Base64.getEncoder();

            System.out.println(args[0] + ":" + encoder.encodeToString(salt)
                    + ":" + encoder.encodeToString(hash));
        } finally {
            Arrays.fill(password, '\0');
        }
    }
}