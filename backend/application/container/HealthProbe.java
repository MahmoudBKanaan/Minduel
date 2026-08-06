import java.net.HttpURLConnection;
import java.net.URI;

/** Minimal dependency-free health probe for the distroless backend image. */
public final class HealthProbe {
    private HealthProbe() {}

    public static void main(String[] arguments) {
        if (arguments.length == 0) {
            System.exit(2);
        }

        for (String argument : arguments) {
            try {
                HttpURLConnection connection =
                        (HttpURLConnection) URI.create(argument).toURL().openConnection();
                connection.setConnectTimeout(2_000);
                connection.setReadTimeout(2_000);
                connection.setInstanceFollowRedirects(false);
                connection.setRequestMethod("GET");
                int status = connection.getResponseCode();
                connection.disconnect();
                if (status < 200 || status >= 300) {
                    System.exit(1);
                }
            } catch (Exception ignored) {
                // Docker records only the exit status; details remain in application logs.
                System.exit(1);
            }
        }
    }
}
