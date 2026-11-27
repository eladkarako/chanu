package com.karako.chanu.multipartmime;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Random;

import okhttp3.MediaType;
import okhttp3.RequestBody;
import okio.BufferedSink;

/**
 * OkHttp request body that serializes the legacy {@link Part} tree as
 * {@code multipart/form-data}. This replaces the old Apache HttpClient entity while
 * keeping the part formatting that 4chan expects.
 */
public class MultipartEntity extends RequestBody {

    public static final String TAG = MultipartEntity.class.getSimpleName();

    private static final String MULTIPART_FORM_CONTENT_TYPE = "multipart/form-data";

    private static final byte[] MULTIPART_CHARS = Part.ascii(
            "-_1234567890abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ");

    protected final Part[] parts;

    private byte[] multipartBoundary;

    public MultipartEntity(Part[] parts) {
        if (parts == null) {
            throw new IllegalArgumentException("parts cannot be null");
        }
        this.parts = parts;
    }

    private static byte[] generateMultipartBoundary() {
        Random rand = new Random();
        byte[] bytes = new byte[rand.nextInt(11) + 30];
        for (int i = 0; i < bytes.length; i++) {
            bytes[i] = MULTIPART_CHARS[rand.nextInt(MULTIPART_CHARS.length)];
        }
        return bytes;
    }

    protected byte[] getMultipartBoundary() {
        if (multipartBoundary == null) {
            multipartBoundary = generateMultipartBoundary();
        }
        return multipartBoundary;
    }

    @Override
    public MediaType contentType() {
        return MediaType.get(MULTIPART_FORM_CONTENT_TYPE + "; boundary="
                + new String(getMultipartBoundary(), java.nio.charset.StandardCharsets.US_ASCII));
    }

    @Override
    public long contentLength() throws IOException {
        return Part.getLengthOfParts(parts, getMultipartBoundary());
    }

    @Override
    public void writeTo(BufferedSink sink) throws IOException {
        OutputStream out = sink.outputStream();
        Part.sendParts(out, parts, getMultipartBoundary());
        out.flush();
    }

    /**
     * Convenience for callers that need the full encoded body in memory.
     */
    public byte[] toByteArray() throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Part.sendParts(out, parts, getMultipartBoundary());
        return out.toByteArray();
    }

    public InputStream getContent() throws IOException {
        return new ByteArrayInputStream(toByteArray());
    }
}
