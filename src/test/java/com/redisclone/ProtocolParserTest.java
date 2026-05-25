package com.redisclone;

import com.redisclone.server.ProtocolParser;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ProtocolParserTest {

    @Test
    void parsesArrayOfBulkStrings() {
        // *3\r\n$3\r\nSET\r\n$3\r\nfoo\r\n$3\r\nbar\r\n
        String raw = "*3\r\n$3\r\nSET\r\n$3\r\nfoo\r\n$3\r\nbar\r\n";
        List<String> tokens = ProtocolParser.parse(raw);
        assertEquals(List.of("SET", "foo", "bar"), tokens);
    }

    @Test
    void parsesSingleBulkString() {
        List<String> tokens = ProtocolParser.parse("$5\r\nhello\r\n");
        assertEquals(List.of("hello"), tokens);
    }

    @Test
    void parsesInlineCommand() {
        // redis-cli sends inline command on startup occasionally
        List<String> tokens = ProtocolParser.parse("PING\r\n");
        assertEquals(List.of("PING"), tokens);
    }

    @Test
    void encodesBulkString() {
        assertEquals("$5\r\nhello\r\n", ProtocolParser.encodeBulkString("hello"));
        assertEquals("$-1\r\n", ProtocolParser.encodeBulkString(null));
    }

    @Test
    void encodesArray() {
        String out = ProtocolParser.encodeArray(List.of("a", "bb"));
        assertEquals("*2\r\n$1\r\na\r\n$2\r\nbb\r\n", out);
    }

    @Test
    void encodesSimpleAndError() {
        assertEquals("+OK\r\n", ProtocolParser.encodeSimpleString("OK"));
        assertEquals("-ERR boom\r\n", ProtocolParser.encodeError("ERR boom"));
        assertEquals(":42\r\n", ProtocolParser.encodeInteger(42));
    }
}
