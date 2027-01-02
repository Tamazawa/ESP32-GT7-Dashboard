#pragma once
#include <stdint.h>
#include <stdlib.h>
#include <string.h>

// installer/ota.txt, written by scripts/sign-update.mjs:
//   GT7-OTA 1
//   version 2.2.0
//   st7789 <size> <sha256> installer/firmware/firmware-st7789.bin
//   sig <signature of everything above, hex>
struct OtaManifest {
    char version[24] = {};
    char path[96] = {};
    uint8_t signature[80] = {};
    size_t signatureLength = 0;
    uint8_t sha256[32] = {};
    uint32_t size = 0;
    size_t signedLength = 0;

    bool parse(const char *text, const char *board) {
        if (strncmp(text, "GT7-OTA 1\n", 10) != 0) return false;
        bool found = false;
        const size_t boardLength = strlen(board);
        for (const char *line = text + 10; *line;) {
            const char *end = strchr(line, '\n');
            if (!end) return false;
            const size_t length = end - line;
            if (!strncmp(line, "sig ", 4)) {
                signedLength = line - text;
                signatureLength = (length - 4) / 2;
                return signatureLength > 0 && signatureLength <= sizeof(signature) &&
                    bytes(line + 4, signature, signatureLength) && found && version[0];
            }
            if (!strncmp(line, "version ", 8)) {
                if (!copy(version, sizeof(version), line + 8, end)) return false;
            } else if (length > boardLength + 1 && !strncmp(line, board, boardLength) && line[boardLength] == ' ') {
                char *rest;
                size = strtoul(line + boardLength + 1, &rest, 10);
                if (*rest != ' ' || end - rest < 67 || rest[65] != ' ') return false;
                if (!bytes(rest + 1, sha256, 32)) return false;
                if (!copy(path, sizeof(path), rest + 66, end)) return false;
                found = size > 0;
            }
            line = end + 1;
        }
        return false;
    }

    // "2.2.0" is newer than "2.1.3" and "2.2.0-test3"; "2.2.0-test4" is newer than "2.2.0-test3".
    static bool newer(const char *offered, const char *current) {
        for (int i = 0; i < 3; ++i) {
            char *a, *b;
            const long x = strtol(offered, &a, 10), y = strtol(current, &b, 10);
            if (x != y) return x > y;
            offered = *a == '.' ? a + 1 : a;
            current = *b == '.' ? b + 1 : b;
        }
        if (*current != '-') return false;
        return *offered == 0 || (!strncmp(offered, "-test", 5) && !strncmp(current, "-test", 5) && atoi(offered + 5) > atoi(current + 5));
    }

private:
    static bool copy(char *out, size_t size, const char *from, const char *end) {
        const size_t length = end - from;
        if (length == 0 || length >= size) return false;
        memcpy(out, from, length);
        out[length] = 0;
        return true;
    }
    static bool bytes(const char *from, uint8_t *out, size_t count) {
        for (size_t i = 0; i < count; ++i) {
            const int high = hex(from[i * 2]), low = high < 0 ? -1 : hex(from[i * 2 + 1]);
            if (low < 0) return false;
            out[i] = high << 4 | low;
        }
        return true;
    }
    static int hex(char c) {
        return c >= '0' && c <= '9' ? c - '0' : c >= 'a' && c <= 'f' ? c - 'a' + 10 : -1;
    }
};
