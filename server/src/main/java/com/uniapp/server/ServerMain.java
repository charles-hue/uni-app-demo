package com.uniapp.server;

import com.uniapp.server.dao.AttendanceDAO;
import com.uniapp.server.net.ClientHandler;

import java.io.IOException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.util.Collections;

public class ServerMain {

    private static final int PORT = 5000;

    public static void main(String[] args) throws IOException {
        // Touching the database first means the server fails immediately if MongoDB is not running,
        // instead of starting and then failing on the first login.
        AttendanceDAO.ensureIndexes();

        ServerSocket serverSocket = new ServerSocket(PORT);
        System.out.println("Crosscheck server listening on port " + PORT);
        printAddresses();

        while (true) {
            Socket socket = serverSocket.accept();
            System.out.println("Client connected.");
            new Thread(new ClientHandler(socket)).start();
        }
    }

    // Lists this machine's network addresses, so you can read out the one clients should type in.
    private static void printAddresses() {
        System.out.println("Clients on this network can connect using one of:");
        try {
            for (NetworkInterface nic : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!nic.isUp() || nic.isLoopback() || nic.isVirtual()) continue;

                for (InetAddress address : Collections.list(nic.getInetAddresses())) {
                    if (address instanceof Inet4Address) {
                        System.out.println("  " + address.getHostAddress() + "   (" + nic.getDisplayName() + ")");
                    }
                }
            }
        } catch (SocketException e) {
            System.out.println("  (could not list network addresses: " + e.getMessage() + ")");
        }
    }
}