import java.net.HttpURLConnection;
import java.net.URI;

/** Minimal dependency-free health probe for the distroless backend image. */
public final class HealthProbe {
    private HealthProbe() {}

    public static void main(String[] arguments) {
        if (arguments.length != 1) {
            System.exit(2);
        }
        try {
            HttpURLConnection connection =
                    (HttpURLConnection) URI.create(arguments[0]).toURL().openConnection();
            connection.setConnectTimeout(2_000);
            connection.setReadTimeout(2_000);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestMethod("GET");
            int status = connection.getResponseCode();
            connection.disconnect();
            if (status >= 200 && status < 300) {
                return;
            }
        } catch (Exception ignored) {
            // Docker records only the exit status; dependency or connection details stay in application logs.
        }
        System.exit(1);
    }
}
