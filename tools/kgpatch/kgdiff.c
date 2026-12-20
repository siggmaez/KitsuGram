/*
 * KitsuGram patch tool: binary delta generator (rsync-style rolling checksum).
 * usage: kgdiff OLD NEW OPS_OUT
 * Writes the raw (uncompressed) operation stream described in docs/PATCHES.md.
 * make_patch.py wraps it with the header, signature and zlib.
 * MIT-style: written for KitsuGram, no third-party code.
 */
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#define B 2048u

static uint8_t *slurp(const char *path, uint64_t *size) {
    FILE *f = fopen(path, "rb");
    if (!f) { perror(path); exit(2); }
    fseek(f, 0, SEEK_END);
    long long n = ftell(f);
    fseek(f, 0, SEEK_SET);
    uint8_t *buf = (uint8_t *)malloc(n > 0 ? (size_t)n : 1);
    if (!buf || (n > 0 && fread(buf, 1, (size_t)n, f) != (size_t)n)) { fprintf(stderr, "read %s failed\n", path); exit(2); }
    fclose(f);
    *size = (uint64_t)n;
    return buf;
}

static void put8(FILE *o, uint8_t v) { fputc(v, o); }
static void put32(FILE *o, uint32_t v) { for (int i = 0; i < 4; i++) fputc((v >> (8 * i)) & 0xff, o); }
static void put64(FILE *o, uint64_t v) { for (int i = 0; i < 8; i++) fputc((int)((v >> (8 * i)) & 0xff), o); }

static void emit_insert(FILE *o, const uint8_t *p, uint64_t len) {
    while (len > 0) {
        uint32_t chunk = len > (1u << 24) ? (1u << 24) : (uint32_t)len;
        put8(o, 2); put32(o, chunk);
        fwrite(p, 1, chunk, o);
        p += chunk; len -= chunk;
    }
}

static void emit_copy(FILE *o, uint64_t off, uint64_t len) {
    while (len > 0) {
        uint32_t chunk = len > (1u << 30) ? (1u << 30) : (uint32_t)len;
        put8(o, 1); put64(o, off); put32(o, chunk);
        off += chunk; len -= chunk;
    }
}

static uint32_t weak_full(const uint8_t *p, uint32_t *pa, uint32_t *pb) {
    uint32_t a = 0, b = 0;
    for (uint32_t i = 0; i < B; i++) { a += p[i]; b += (B - i) * p[i]; }
    *pa = a; *pb = b;
    return (a & 0xffff) | ((b & 0xffff) << 16);
}

int main(int argc, char **argv) {
    if (argc != 4) { fprintf(stderr, "usage: kgdiff OLD NEW OPS_OUT\n"); return 1; }
    uint64_t n, m;
    uint8_t *oldb = slurp(argv[1], &n);
    uint8_t *newb = slurp(argv[2], &m);
    FILE *out = fopen(argv[3], "wb");
    if (!out) { perror(argv[3]); return 2; }

    uint64_t blocks = n / B;
    uint64_t tsize = 1;
    while (tsize < blocks * 2 + 2) tsize <<= 1;
    uint32_t *head = (uint32_t *)calloc(tsize, sizeof(uint32_t));
    uint32_t *next = (uint32_t *)calloc(blocks + 1, sizeof(uint32_t));
    uint32_t *wk = (uint32_t *)calloc(blocks + 1, sizeof(uint32_t));
    if (!head || !next || !wk) { fprintf(stderr, "out of memory\n"); return 2; }
    for (uint64_t i = 0; i < blocks; i++) {
        uint32_t a, b;
        uint32_t w = weak_full(oldb + i * B, &a, &b);
        wk[i] = w;
        uint64_t h = w & (tsize - 1);
        next[i] = head[h];
        head[h] = (uint32_t)(i + 1);
    }

    uint64_t pos = 0, lit = 0;
    uint32_t a = 0, b = 0, w = 0;
    int have = 0;
    while (pos + B <= m) {
        if (!have) { w = weak_full(newb + pos, &a, &b); have = 1; }
        uint32_t cand = head[w & (tsize - 1)];
        int tries = 0;
        int64_t found = -1;
        while (cand && tries < 64) {
            uint64_t bi = cand - 1;
            if (wk[bi] == w && memcmp(newb + pos, oldb + bi * B, B) == 0) { found = (int64_t)(bi * B); break; }
            cand = next[bi];
            tries++;
        }
        if (found >= 0) {
            uint64_t off = (uint64_t)found, len = B;
            while (pos + len < m && off + len < n && newb[pos + len] == oldb[off + len]) len++;
            while (pos > lit && off > 0 && newb[pos - 1] == oldb[off - 1]) { pos--; off--; len++; }
            emit_insert(out, newb + lit, pos - lit);
            emit_copy(out, off, len);
            pos += len; lit = pos; have = 0;
        } else {
            if (pos + B < m) {
                uint32_t xo = newb[pos], xi = newb[pos + B];
                a = a - xo + xi;
                b = b - B * xo + a;
                w = (a & 0xffff) | ((b & 0xffff) << 16);
            }
            pos++;
        }
    }
    emit_insert(out, newb + lit, m - lit);
    put8(out, 0);
    fclose(out);
    return 0;
}
