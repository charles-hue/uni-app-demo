package com.uniapp.client.net;

import com.uniapp.common.message.Message;
import com.uniapp.common.message.ObjectFilters;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;

// One open socket for the whole session. Every request goes through request().
public class ServerConnection {

    private static final int PORT = 5000;
    private static final int CONNECT_TIMEOUT_MS = 3000;
    // A reply that takes longer than this is treated as a lost connection, and the user is signed out,
    // so it is generous enough that a slow moment does not cause a false alarm.
    private static final int READ_TIMEOUT_MS = 15000;

    private final String host;
    private final Socket socket;
    private final ObjectOutputStream out;
    private final ObjectInputStream in;

    // host is whatever the user typed on the login screen: "localhost", or the server laptop's address.
    public ServerConnection(String host) throws IOException {
        this.host = host;

        socket = new Socket();
        socket.connect(new InetSocketAddress(host, PORT), CONNECT_TIMEOUT_MS);
        socket.setSoTimeout(READ_TIMEOUT_MS);

        // Output stream first, then flush, then input stream (same order as the server).
        out = new ObjectOutputStream(socket.getOutputStream());
        out.flush();
        in = new ObjectInputStream(socket.getInputStream());

        // Only the classes the server is supposed to send may be built here.
        in.setObjectInputFilter(ObjectFilters.forClient());
    }

    public String getHost() {
        return host;
    }

    // synchronized so two background threads cannot interleave writes and reads on the same socket.
    public synchronized Message request(Message m) throws IOException, ClassNotFoundException {
        out.writeObject(m);
        out.flush();
        out.reset(); // never resend a stale cached copy of an object
        return (Message) in.readObject();
    }

    public void close() {
        try {
            socket.close();
        } catch (IOException ignored) {
        }
    }
}