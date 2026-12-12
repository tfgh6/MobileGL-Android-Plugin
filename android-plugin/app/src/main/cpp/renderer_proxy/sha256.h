// SPDX-License-Identifier: LGPL-3.0-only

#pragma once

#include <stddef.h>
#include <stdint.h>

typedef struct {
    uint32_t state[8];
    uint64_t bit_count;
    uint8_t data[64];
    size_t data_size;
} mgl_sha256_ctx;

void mgl_sha256_init(mgl_sha256_ctx *ctx);
void mgl_sha256_update(mgl_sha256_ctx *ctx, const uint8_t *data, size_t length);
void mgl_sha256_final(mgl_sha256_ctx *ctx, uint8_t digest[32]);
void mgl_sha256_hex(const uint8_t digest[32], char hex[65]);
