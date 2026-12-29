package com.waregang.receivingservice.idempotency.internal;

import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

/**
 * Buffers a bounded non-multipart request body so {@link IdempotencyInterceptor#preHandle}
 * can compute a SHA-256 payload fingerprint without consuming the stream from Spring MVC.
 */
final class CachedBodyHttpServletRequest extends HttpServletRequestWrapper {

    static final int MAX_CACHED_BODY_BYTES = 1024 * 1024;

    private final byte[] cachedBody;

    private CachedBodyHttpServletRequest(HttpServletRequest request, byte[] cachedBody) {
        super(request);
        this.cachedBody = cachedBody;
    }

    static HttpServletRequest wrapIfEligible(HttpServletRequest request) throws IOException {
        if (request instanceof CachedBodyHttpServletRequest) {
            return request;
        }
        String contentType = request.getContentType();
        if (contentType != null && contentType.regionMatches(true, 0, "multipart/", 0, "multipart/".length())) {
            return request;
        }
        long contentLength = request.getContentLengthLong();
        if (contentLength > MAX_CACHED_BODY_BYTES) {
            return request;
        }

        byte[] bytes = readUpTo(request.getInputStream(), MAX_CACHED_BODY_BYTES + 1);
        if (bytes.length > MAX_CACHED_BODY_BYTES) {
            return new ReplayPrefixHttpServletRequest(request, bytes);
        }
        return new CachedBodyHttpServletRequest(request, bytes);
    }

    byte[] getCachedBody() {
        return cachedBody;
    }

    @Override
    public ServletInputStream getInputStream() {
        return new ByteArrayServletInputStream(cachedBody);
    }

    @Override
    public BufferedReader getReader() {
        String encoding = getCharacterEncoding();
        Charset charset = encoding != null && !encoding.isBlank() ? Charset.forName(encoding) : StandardCharsets.UTF_8;
        return new BufferedReader(new InputStreamReader(getInputStream(), charset));
    }

    private static byte[] readUpTo(InputStream in, int maxBytes) throws IOException {
        byte[] buffer = in.readNBytes(maxBytes);
        return buffer;
    }

    private static final class ByteArrayServletInputStream extends ServletInputStream {
        private final ByteArrayInputStream delegate;

        private ByteArrayServletInputStream(byte[] bytes) {
            this.delegate = new ByteArrayInputStream(bytes);
        }

        @Override
        public int read() {
            return delegate.read();
        }

        @Override
        public int read(byte[] b, int off, int len) {
            return delegate.read(b, off, len);
        }

        @Override
        public boolean isFinished() {
            return delegate.available() == 0;
        }

        @Override
        public boolean isReady() {
            return true;
        }

        @Override
        public void setReadListener(ReadListener readListener) {
            throw new UnsupportedOperationException("Async read is not supported");
        }
    }

    /**
     * Replays already-read prefix bytes followed by the remainder of the underlying stream when a body exceeds the cap.
     */
    private static final class ReplayPrefixHttpServletRequest extends HttpServletRequestWrapper {
        private final byte[] prefix;
        private final ServletInputStream delegate;

        private ReplayPrefixHttpServletRequest(HttpServletRequest request, byte[] prefix) throws IOException {
            super(request);
            this.prefix = prefix;
            this.delegate = request.getInputStream();
        }

        @Override
        public ServletInputStream getInputStream() {
            return new ServletInputStream() {
                private int pos = 0;

                @Override
                public int read() throws IOException {
                    if (pos < prefix.length) {
                        return prefix[pos++] & 0xFF;
                    }
                    return delegate.read();
                }

                @Override
                public int read(byte[] b, int off, int len) throws IOException {
                    if (pos < prefix.length) {
                        int n = Math.min(len, prefix.length - pos);
                        System.arraycopy(prefix, pos, b, off, n);
                        pos += n;
                        return n;
                    }
                    return delegate.read(b, off, len);
                }

                @Override
                public boolean isFinished() {
                    return pos >= prefix.length && delegate.isFinished();
                }

                @Override
                public boolean isReady() {
                    return pos < prefix.length || delegate.isReady();
                }

                @Override
                public void setReadListener(ReadListener readListener) {
                    throw new UnsupportedOperationException("Async read is not supported");
                }
            };
        }
    }
}
