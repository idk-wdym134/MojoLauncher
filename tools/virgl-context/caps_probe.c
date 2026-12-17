/* Alpha 1.8: legacy VTest capset wire probe, pinned protocol from
 * Container-On-Android/virglrenderer 30b31117. Local diagnostic socket only.
 * GET_CAPS/GET_CAPS2 return a byte count plus one, not a dword count.
 */
#include <errno.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/socket.h>
#include <sys/time.h>
#include <sys/un.h>
#include <unistd.h>

enum { GET_CAPS = 1, CREATE_RENDERER = 8, GET_CAPS2 = 9 };
static int transfer(int fd, void *buf, size_t count, int sending)
{
    unsigned char *p = buf;
    while (count) {
        ssize_t n = sending ? send(fd, p, count, MSG_NOSIGNAL) : recv(fd, p, count, 0);
        if (n < 0 && errno == EINTR) continue;
        if (n <= 0) { if (n == 0) errno = ECONNRESET; return -1; }
        p += n;
        count -= (size_t)n;
    }
    return 0;
}
static uint32_t word(const unsigned char *p, size_t offset)
{
    uint32_t value;
    memcpy(&value, p + offset, sizeof(value));
    return value;
}
static int get_caps(int fd, uint32_t cmd, uint32_t id)
{
    uint32_t req[2] = {0, cmd}, hdr[2];
    if (transfer(fd, req, sizeof(req), 1) || transfer(fd, hdr, sizeof(hdr), 0)) {
        perror("VTest capset I/O"); return 0;
    }
    printf("VTEST_REPLY capset=%u header_length=%u header_id=%u\n", id, hdr[0], hdr[1]);
    /* v1 is 308 bytes in the pinned wire ABI; tolerate extension of payload. */
    if (hdr[1] != id || hdr[0] < 309 || hdr[0] > 65537) {
        puts("Invalid VTest capset response"); return 0;
    }
    size_t size = hdr[0] - 1;
    unsigned char *caps = malloc(size);
    if (!caps) { perror("malloc"); return 0; }
    if (transfer(fd, caps, size, 0)) {
        perror("VTest caps payload"); free(caps); return 0;
    }
    /* max_version, four 64-byte format masks, 32-bit bool set, GLSL level.
     * This is a prefix of both virgl_caps_v1 and virgl_caps_v2. */
    printf("VTEST_WIRE capset=%u bytes=%zu max_version=%u boolset=0x%08x glsl_level=%u max_texture_array_layers=%u max_render_targets=%u max_uniform_blocks=%u\n",
           id, size, word(caps, 0), word(caps, 260), word(caps, 264),
           word(caps, 268), word(caps, 280), word(caps, 296));
    free(caps);
    return 1;
}
int main(int argc, char **argv)
{
    setvbuf(stdout, NULL, _IONBF, 0);
    setvbuf(stderr, NULL, _IONBF, 0);
    if (argc != 2) { fputs("usage: caps SOCKET\n", stderr); return 2; }
    struct sockaddr_un addr = {0};
    addr.sun_family = AF_UNIX;
    if (strlen(argv[1]) >= sizeof(addr.sun_path)) { puts("Socket path too long"); return 2; }
    strcpy(addr.sun_path, argv[1]);
    int fd = socket(AF_UNIX, SOCK_STREAM, 0);
    if (fd < 0) { perror("socket"); return 2; }
    struct timeval timeout = { .tv_sec = 10, .tv_usec = 0 };
    if (setsockopt(fd, SOL_SOCKET, SO_RCVTIMEO, &timeout, sizeof(timeout)) ||
        setsockopt(fd, SOL_SOCKET, SO_SNDTIMEO, &timeout, sizeof(timeout)) ||
        connect(fd, (struct sockaddr *)&addr, sizeof(addr))) {
        perror("VTest socket setup"); close(fd); return 2;
    }
    char name[] = "MJLauncher Alpha 1.8 capset probe";
    uint32_t create[2] = {sizeof(name), CREATE_RENDERER};
    if (transfer(fd, create, sizeof(create), 1) || transfer(fd, name, sizeof(name), 1)) {
        perror("VTest create renderer"); close(fd); return 2;
    }
    int v1 = get_caps(fd, GET_CAPS, 1);
    int v2 = v1 ? get_caps(fd, GET_CAPS2, 2) : 0;
    close(fd);
    printf("VTEST_CAPSET_MATRIX: %d/2 responses received\n", v1 + v2);
    return v1 && v2 ? 0 : 1;
}
