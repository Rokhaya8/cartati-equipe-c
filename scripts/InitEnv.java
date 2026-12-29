import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Complète le fichier .env : ajoute les variables manquantes de .env.example avec des valeurs aléatoires.
 * Une valeur déjà présente n'est jamais modifiée, et aucune valeur n'est affichée.
 *
 * Utilisation, depuis la racine du dépôt :
 *   java scripts/InitEnv.java                               (équipe C)
 *   java scripts/InitEnv.java ../cartati-emetteur/.env      (équipes A et B : reprend les secrets partagés)
 */
public class InitEnv {

    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    public static void main(String[] args) throws Exception {
        Path env = Path.of(".env");
        Map<String, String> current = read(env);
        Map<String, String> shared = args.length > 0 ? read(Path.of(args[0])) : Map.of();

        List<String> added = new ArrayList<>();
        for (Map.Entry<String, String> expected : read(Path.of(".env.example")).entrySet()) {
            String name = expected.getKey();
            if (!current.getOrDefault(name, "").isBlank()) {
                continue;
            }
            boolean fromOtherRepository = isShared(name) && shared.containsKey(name);
            String value = fromOtherRepository ? shared.get(name)
                    : expected.getValue().isBlank() ? generate(name) : expected.getValue();
            current.put(name, value);
            added.add(name + (fromOtherRepository ? " (repris de l'autre dépôt)" : ""));
        }

        List<String> lines = new ArrayList<>();
        lines.add("# Secrets locaux. Ne jamais commiter ce fichier.");
        current.forEach((name, value) -> lines.add(name + "=" + value));
        Files.write(env, lines);
        System.out.println(added.isEmpty() ? "Rien à ajouter." : "Ajouté : " + String.join(", ", added));
    }

    /** Valeurs qui doivent être les mêmes dans deux dépôts. */
    private static boolean isShared(String name) {
        return name.endsWith("_CLIENT_SECRET") || name.equals("RABBITMQ_PASSWORD");
    }

    private static Map<String, String> read(Path file) throws IOException {
        Map<String, String> values = new LinkedHashMap<>();
        if (Files.exists(file)) {
            for (String line : Files.readAllLines(file)) {
                int equals = line.indexOf('=');
                if (equals > 0 && !line.startsWith("#")) {
                    values.put(line.substring(0, equals).trim(), line.substring(equals + 1).trim());
                }
            }
        }
        return values;
    }

    private static String generate(String name) throws Exception {
        if (name.equals("JWT_PRIVATE_KEY")) {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048, RANDOM);
            return Base64.getEncoder().encodeToString(generator.generateKeyPair().getPrivate().getEncoded());
        }
        if (name.endsWith("_KEY")) {
            byte[] key = new byte[32];
            RANDOM.nextBytes(key);
            return Base64.getEncoder().encodeToString(key);
        }
        StringBuilder password = new StringBuilder("Aa2");
        while (password.length() < 40) {
            password.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return password.toString();
    }
}
