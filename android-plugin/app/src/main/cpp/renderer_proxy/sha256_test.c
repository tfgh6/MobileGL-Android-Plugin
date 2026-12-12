// SPDX-License-Identifier: LGPL-3.0-only

#include "sha256.h"

#include <stdio.h>
#include <string.h>

static int expect_digest(const char *label, const uint8_t *data, size_t length, const char *expected) {
    mgl_sha256_ctx ctx;
    uint8_t digest[32];
    char hex[65];
    mgl_sha256_init(&ctx);
    mgl_sha256_update(&ctx, data, length);
    mgl_sha256_final(&ctx, digest);
    mgl_sha256_hex(digest, hex);
    if (strcmp(hex, expected) == 0) return 0;
    fprintf(stderr, "%s: expected %s, got %s\n", label, expected, hex);
    return 1;
}

int main(void) {
    static const uint8_t abc[] = {'a', 'b', 'c'};
    static uint8_t million_a[1000000];
    memset(million_a, 'a', sizeof(million_a));
    if (expect_digest("empty", NULL, 0, "e3b0c44298fc1c149afbf4c8996fb924"
                                          "27ae41e4649b934ca495991b7852b855") != 0) {
        return 1;
    }
    if (expect_digest("abc", abc, sizeof(abc), "ba7816bf8f01cfea414140de5dae2223"
                                                "b00361a396177a9cb410ff61f20015ad") != 0) {
        return 1;
    }
    if (expect_digest("million-a", million_a, sizeof(million_a),
                      "cdc76e5c9914fb9281a1c7e284d73e67"
                      "f1809a48a497200e046d39ccc7112cd0") != 0) {
        return 1;
    }
    puts("sha256 vectors passed");
    return 0;
}
