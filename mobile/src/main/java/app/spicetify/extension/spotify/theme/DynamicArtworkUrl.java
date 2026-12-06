package app.spicetify.extension.spotify.theme;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;

/** Pure Java allowlist for anonymous requests to Spotify artwork hosts. */
final class DynamicArtworkUrl {
    private DynamicArtworkUrl() {}

    static String allowedUrl(String value) {
        if (value == null) return null;
        if (value.startsWith("spotify:image:")) {
            String id = value.substring("spotify:image:".length());
            return id.matches("[a-fA-F0-9]{40}") ? "https://i.scdn.co/image/" + id : null;
        }
        try {
            URI uri = new URI(value);
            String host = uri.getHost();
            if (!"https".equalsIgnoreCase(uri.getScheme()) || host == null || uri.getUserInfo() != null
                    || (uri.getPort() != -1 && uri.getPort() != 443)) return null;
            host = host.toLowerCase(Locale.ROOT);
            if (!host.equals("i.scdn.co") && !host.equals("mosaic.scdn.co")) return null;
            return uri.toASCIIString();
        } catch (URISyntaxException invalid) {
            return null;
        }
    }
}
