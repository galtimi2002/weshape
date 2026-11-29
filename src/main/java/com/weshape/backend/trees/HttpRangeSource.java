package com.weshape.backend.trees;

import com.weshape.backend.wind.RangeSource;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Arrays;

/** Range reads from a public web address (an open S3 bucket): no signing. */
public class HttpRangeSource implements RangeSource {

    private final String base;
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    /** @param base the address the keys are added to, ending with "/" */
    public HttpRangeSource(String base) {
        this.base = base.endsWith("/") ? base : base + "/";
    }

    @Override
    public byte[] read(String key, long offset, int length) throws IOException {
        byte[] body = get(key, "bytes=" + offset + "-" + (offset + length - 1));
        if (body.length > length) {
            // A 200 instead of 206: the server ignored the range; keep the part asked for.
            int from = (int) Math.min(offset, body.length);
            return Arrays.copyOfRange(body, from, Math.min(body.length, from + length));
        }
        return body;
    }

    @Override
    public byte[] readAll(String key) throws IOException {
        return get(key, null);
    }

    @Override
    public String describe() {
        return base;
    }

    private byte[] get(String key, String range) throws IOException {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(base + key)).timeout(Duration.ofSeconds(30)).GET();
        if (range != null) request.header("Range", range);
        IOException last = null;
        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                HttpResponse<byte[]> response = http.send(request.build(), HttpResponse.BodyHandlers.ofByteArray());
                int status = response.statusCode();
                if (status == 404 || status == 403) throw new FileNotFoundException(base + key);
                if (status == 200 || status == 206) return response.body();
                last = new IOException(base + key + " answered " + status);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("interrupted", e);
            } catch (FileNotFoundException e) {
                throw e;
            } catch (IOException e) {
                last = e;
            }
        }
        throw last;
    }
}
