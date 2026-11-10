package hr.fer.aaobdii.transport;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

public interface ObdTransport {
    String getName();

    void connect(int timeoutMs) throws IOException;

    InputStream getInputStream() throws IOException;

    OutputStream getOutputStream() throws IOException;

    void close();
}
