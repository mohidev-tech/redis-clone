package com.redisclone.server;

import com.redisclone.store.DataStore;
import com.redisclone.store.RedisValue;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public class ClientHandler extends SimpleChannelInboundHandler<ByteBuf> {

    private static final Logger log = LoggerFactory.getLogger(ClientHandler.class);
    private final DataStore dataStore;

    public ClientHandler(DataStore dataStore) {
        this.dataStore = dataStore;
    }

    @Override
    public void channelRead0(ChannelHandlerContext ctx, ByteBuf msg) {
        try {
            String input = msg.toString(StandardCharsets.UTF_8);
            List<String> command = ProtocolParser.parse(input);
            if (command.isEmpty()) {
                write(ctx, ProtocolParser.encodeError("ERR empty command"));
                return;
            }
            write(ctx, executeCommand(command));
        } catch (Exception e) {
            log.error("Error processing command", e);
            write(ctx, ProtocolParser.encodeError("ERR " + e.getMessage()));
        }
    }

    private void write(ChannelHandlerContext ctx, String s) {
        ctx.writeAndFlush(Unpooled.copiedBuffer(s, StandardCharsets.UTF_8));
    }

    private String executeCommand(List<String> command) {
        String cmd = command.get(0).toUpperCase();
        return switch (cmd) {
            case "GET"      -> handleGet(command);
            case "SET"      -> handleSet(command);
            case "DEL"      -> handleDel(command);
            case "EXISTS"   -> handleExists(command);
            case "EXPIRE"   -> handleExpire(command);
            case "TTL"      -> handleTtl(command);
            case "KEYS"     -> handleKeys(command);
            case "FLUSHALL" -> handleFlushAll();
            case "INCR"     -> handleIncr(command);
            case "PING"     -> ProtocolParser.encodeSimpleString("PONG");
            case "ECHO"     -> ProtocolParser.encodeBulkString(command.size() > 1 ? command.get(1) : "");
            case "COMMAND"  -> ProtocolParser.encodeArray(List.of()); // for redis-cli handshake
            default         -> ProtocolParser.encodeError("ERR unknown command '" + cmd + "'");
        };
    }

    private String handleGet(List<String> command) {
        if (command.size() < 2) return wrongArgs("get");
        RedisValue v = dataStore.get(command.get(1));
        return ProtocolParser.encodeBulkString(v == null ? null : v.getValue().toString());
    }

    private String handleSet(List<String> command) {
        if (command.size() < 3) return wrongArgs("set");
        String key = command.get(1);
        String value = command.get(2);
        long exp = -1;
        if (command.size() >= 5 && "EX".equalsIgnoreCase(command.get(3))) {
            try {
                long seconds = Long.parseLong(command.get(4));
                exp = System.currentTimeMillis() + (seconds * 1000);
            } catch (NumberFormatException ignored) { /* keep no-expiry */ }
        }
        dataStore.set(key, RedisValue.builder()
                .value(value)
                .type(RedisValue.ValueType.STRING)
                .expirationTime(exp)
                .build());
        return ProtocolParser.encodeSimpleString("OK");
    }

    private String handleDel(List<String> command) {
        if (command.size() < 2) return wrongArgs("del");
        int count = 0;
        for (int i = 1; i < command.size(); i++) {
            if (dataStore.exists(command.get(i))) {
                dataStore.delete(command.get(i));
                count++;
            }
        }
        return ProtocolParser.encodeInteger(count);
    }

    private String handleExists(List<String> command) {
        if (command.size() < 2) return wrongArgs("exists");
        int count = 0;
        for (int i = 1; i < command.size(); i++) {
            if (dataStore.exists(command.get(i))) count++;
        }
        return ProtocolParser.encodeInteger(count);
    }

    private String handleExpire(List<String> command) {
        if (command.size() < 3) return wrongArgs("expire");
        long seconds;
        try { seconds = Long.parseLong(command.get(2)); }
        catch (NumberFormatException e) { return ProtocolParser.encodeError("ERR value is not an integer"); }

        if (!dataStore.exists(command.get(1))) return ProtocolParser.encodeInteger(0);
        dataStore.expire(command.get(1), seconds * 1000);
        return ProtocolParser.encodeInteger(1);
    }

    private String handleTtl(List<String> command) {
        if (command.size() < 2) return wrongArgs("ttl");
        long ttl = dataStore.ttl(command.get(1));
        return ProtocolParser.encodeInteger(ttl);
    }

    private String handleKeys(List<String> command) {
        if (command.size() < 2) return wrongArgs("keys");
        Set<String> keys = dataStore.keys(command.get(1));
        return ProtocolParser.encodeArray(new ArrayList<>(keys));
    }

    private String handleFlushAll() {
        dataStore.flushAll();
        return ProtocolParser.encodeSimpleString("OK");
    }

    private String handleIncr(List<String> command) {
        if (command.size() < 2) return wrongArgs("incr");
        String key = command.get(1);
        RedisValue v = dataStore.get(key);
        long newValue = 1;
        if (v != null) {
            try {
                newValue = Long.parseLong(v.getValue().toString()) + 1;
            } catch (NumberFormatException e) {
                return ProtocolParser.encodeError("ERR value is not an integer or out of range");
            }
        }
        dataStore.set(key, RedisValue.builder()
                .value(String.valueOf(newValue))
                .type(RedisValue.ValueType.STRING)
                .expirationTime(-1)
                .build());
        return ProtocolParser.encodeInteger(newValue);
    }

    private static String wrongArgs(String cmd) {
        return ProtocolParser.encodeError("ERR wrong number of arguments for '" + cmd + "' command");
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        log.error("Channel exception", cause);
        ctx.close();
    }
}
