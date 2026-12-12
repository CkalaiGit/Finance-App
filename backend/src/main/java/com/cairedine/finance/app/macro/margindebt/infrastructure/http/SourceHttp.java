package com.cairedine.finance.app.macro.margindebt.infrastructure.http;

import com.cairedine.finance.app.shared.exceptions.ExternalSourceException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.function.Supplier;

/**
 * Appels HTTP vers les sources, avec des erreurs publiables : ni URL, ni corps de réponse, ni exception d'origine,
 * car l'URL FRED contient la clé d'API.
 */
public final class SourceHttp {

    private SourceHttp() {
    }

    /**
     * Télécharge un fichier en refusant de lire plus de {@code maxBytes}.
     */
    public static byte[] download(RestClient client, URI uri, int maxBytes, Duration timeout) {
        return call(timeout, () -> client.get().uri(uri).exchange((request, response) -> {
            if (!response.getStatusCode().is2xxSuccessful()) {
                throw new ExternalSourceException("Réponse HTTP " + response.getStatusCode().value());
            }
            byte[] content = response.getBody().readNBytes(maxBytes + 1);
            if (content.length > maxBytes) {
                throw new ExternalSourceException("Fichier trop volumineux (limite : " + maxBytes / 1_048_576 + " Mo)");
            }
            return content;
        }));
    }

    /**
     * Exécute un appel et traduit tout échec en {@link ExternalSourceException}.
     */
    public static <T> T call(Duration timeout, Supplier<T> request) {
        try {
            return request.get();
        } catch (ExternalSourceException ex) {
            throw ex;
        } catch (RestClientResponseException ex) {
            throw new ExternalSourceException("Réponse HTTP " + ex.getStatusCode().value());
        } catch (RuntimeException ex) {
            if (isTimeout(ex)) {
                throw new ExternalSourceException("Timeout après " + timeout.toSeconds() + " s");
            }
            throw new ExternalSourceException(
                    ex instanceof ResourceAccessException ? "Source injoignable" : "Réponse illisible");
        }
    }

    private static boolean isTimeout(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof HttpTimeoutException || cause instanceof SocketTimeoutException) {
                return true;
            }
        }
        return false;
    }
}
