/* Vicro TV: decodificador FFmpeg de vídeo propio (JNI), compilado desde
 * FFmpeg 6.0 con MPEG-1/2. No depende de la extensión Jellyfin de audio. */
#include <jni.h>
#include <stdlib.h>
#include <string.h>
#include <stdint.h>
#include <android/native_window.h>
#include <android/native_window_jni.h>
#include "libavcodec/avcodec.h"
#include "libavutil/frame.h"
#include "libavutil/pixfmt.h"
#include "libavutil/mem.h"

typedef struct {
    AVCodecContext *ctx;
    AVPacket *pkt;
    AVFrame *frame;
    int haveFrame;
    int64_t ptsUs;
} VCtx;

static int64_t frame_pts_us(AVFrame *f) {
    if (f->best_effort_timestamp == AV_NOPTS_VALUE) return INT64_MIN;
    return f->best_effort_timestamp; /* ya viene en us: pkt pts en us */
}

JNIEXPORT jboolean JNICALL
Java_com_vicro_iptv_FfmpegVideoRenderer_00024NativeVideo_nativeSupportsCodec(JNIEnv *env, jclass cls,
        jstring codecName) {
    if (!codecName) return JNI_FALSE;
    const char *name = (*env)->GetStringUTFChars(env, codecName, NULL);
    if (!name) return JNI_FALSE;
    const AVCodec *codec = avcodec_find_decoder_by_name(name);
    (*env)->ReleaseStringUTFChars(env, codecName, name);
    return codec ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jlong JNICALL
Java_com_vicro_iptv_FfmpegVideoRenderer_00024NativeVideo_init(JNIEnv *env, jclass cls,
        jstring codecName, jbyteArray extra) {
    const char *name = (*env)->GetStringUTFChars(env, codecName, NULL);
    const AVCodec *codec = avcodec_find_decoder_by_name(name);
    (*env)->ReleaseStringUTFChars(env, codecName, name);
    if (!codec) return 0;
    VCtx *v = calloc(1, sizeof(VCtx));
    if (!v) return 0;
    v->ctx = avcodec_alloc_context3(codec);
    v->pkt = av_packet_alloc();
    v->frame = av_frame_alloc();
    if (!v->ctx || !v->pkt || !v->frame) goto fail;
    v->ctx->thread_count = 4;
    v->ctx->pkt_timebase = (AVRational){1, 1000000};
    v->ctx->thread_type = FF_THREAD_FRAME | FF_THREAD_SLICE;
    if (extra) {
        jsize n = (*env)->GetArrayLength(env, extra);
        if (n > 0) {
            v->ctx->extradata = av_mallocz(n + AV_INPUT_BUFFER_PADDING_SIZE);
            if (v->ctx->extradata) {
                (*env)->GetByteArrayRegion(env, extra, 0, n, (jbyte *)v->ctx->extradata);
                v->ctx->extradata_size = n;
            }
        }
    }
    if (avcodec_open2(v->ctx, codec, NULL) < 0) goto fail;
    return (jlong)(intptr_t)v;
fail:
    if (v->ctx) avcodec_free_context(&v->ctx);
    if (v->pkt) av_packet_free(&v->pkt);
    if (v->frame) av_frame_free(&v->frame);
    free(v);
    return 0;
}

/* Devuelve 1 cuadro listo (meta=w,h,sy,su,sv,fmt), 0 necesita mas, -1 error. */
JNIEXPORT jint JNICALL
Java_com_vicro_iptv_FfmpegVideoRenderer_00024NativeVideo_decode(JNIEnv *env, jclass cls,
        jlong handle, jobject data, jint size, jlong ptsUs, jintArray meta) {
    VCtx *v = (VCtx *)(intptr_t)handle;
    if (!v) return -1;
    v->haveFrame = 0;
    if (data && size > 0) {
        uint8_t *buf = (*env)->GetDirectBufferAddress(env, data);
        if (!buf) return -1;
        /* copia con padding: el ByteBuffer de ExoPlayer no garantiza padding */
        uint8_t *copy = av_malloc(size + AV_INPUT_BUFFER_PADDING_SIZE);
        if (!copy) return -1;
        memcpy(copy, buf, size);
        memset(copy + size, 0, AV_INPUT_BUFFER_PADDING_SIZE);
        av_packet_unref(v->pkt);
        /* Transfiere la propiedad del buffer al AVPacket para que unref lo libere. */
        if (av_packet_from_data(v->pkt, copy, size) < 0) {
            av_free(copy);
            return -1;
        }
        v->pkt->pts = ptsUs;
        v->pkt->dts = ptsUs;
        v->pkt->time_base = (AVRational){1, 1000000};
        int r = avcodec_send_packet(v->ctx, v->pkt);
        av_packet_unref(v->pkt);
        if (r < 0 && r != AVERROR(EAGAIN)) return -1;
    } else {
        avcodec_send_packet(v->ctx, NULL); /* flush EOS */
    }
    int r = avcodec_receive_frame(v->ctx, v->frame);
    if (r == AVERROR(EAGAIN) || r == AVERROR_EOF) return 0;
    if (r < 0) return -1;
    v->haveFrame = 1;
    v->ptsUs = frame_pts_us(v->frame);
    jint m[6];
    m[0] = v->frame->width;
    m[1] = v->frame->height;
    m[2] = v->frame->width;
    m[3] = (v->frame->width + 1) / 2;
    m[4] = (v->frame->width + 1) / 2;
    m[5] = v->frame->format;
    (*env)->SetIntArrayRegion(env, meta, 0, 6, m);
    return 1;
}

static void copy_plane8(uint8_t *dst, int dstStride, const uint8_t *src, int srcStride,
                        int w, int h) {
    for (int y = 0; y < h; y++) memcpy(dst + y * dstStride, src + y * srcStride, w);
}
static void copy_plane10(uint8_t *dst, int dstStride, const uint8_t *src, int srcStride,
                         int w, int h) {
    for (int y = 0; y < h; y++) {
        const uint16_t *s = (const uint16_t *)(src + y * srcStride);
        uint8_t *d = dst + y * dstStride;
        for (int x = 0; x < w; x++) d[x] = (uint8_t)(s[x] >> 2);
    }
}

JNIEXPORT jboolean JNICALL
Java_com_vicro_iptv_FfmpegVideoRenderer_00024NativeVideo_copyFrame(JNIEnv *env, jclass cls,
        jlong handle, jobject yb, jobject ub, jobject vb) {
    VCtx *v = (VCtx *)(intptr_t)handle;
    if (!v || !v->haveFrame) return JNI_FALSE;
    AVFrame *f = v->frame;
    uint8_t *dy = (*env)->GetDirectBufferAddress(env, yb);
    uint8_t *du = (*env)->GetDirectBufferAddress(env, ub);
    uint8_t *dv = (*env)->GetDirectBufferAddress(env, vb);
    if (!dy || !du || !dv) return JNI_FALSE;
    int w = f->width, h = f->height, cw = (w + 1) / 2, ch = (h + 1) / 2;
    switch (f->format) {
        case AV_PIX_FMT_YUV420P:
        case AV_PIX_FMT_YUVJ420P:
            copy_plane8(dy, w, f->data[0], f->linesize[0], w, h);
            copy_plane8(du, cw, f->data[1], f->linesize[1], cw, ch);
            copy_plane8(dv, cw, f->data[2], f->linesize[2], cw, ch);
            break;
        case AV_PIX_FMT_YUV422P:
        case AV_PIX_FMT_YUVJ422P:
            copy_plane8(dy, w, f->data[0], f->linesize[0], w, h);
            /* Convert 4:2:2 to 4:2:0 by vertically averaging each chroma pair. */
            for (int y = 0; y < ch; y++) {
                int y0 = y * 2;
                int y1 = y0 + 1 < h ? y0 + 1 : y0;
                const uint8_t *u0 = f->data[1] + y0 * f->linesize[1];
                const uint8_t *u1 = f->data[1] + y1 * f->linesize[1];
                const uint8_t *v0 = f->data[2] + y0 * f->linesize[2];
                const uint8_t *v1 = f->data[2] + y1 * f->linesize[2];
                for (int x = 0; x < cw; x++) {
                    du[y * cw + x] = (uint8_t)(((int)u0[x] + u1[x] + 1) >> 1);
                    dv[y * cw + x] = (uint8_t)(((int)v0[x] + v1[x] + 1) >> 1);
                }
            }
            break;
        case AV_PIX_FMT_NV12:
            copy_plane8(dy, w, f->data[0], f->linesize[0], w, h);
            for (int y = 0; y < ch; y++)
                for (int x = 0; x < cw; x++) {
                    du[y * cw + x] = f->data[1][y * f->linesize[1] + 2 * x];
                    dv[y * cw + x] = f->data[1][y * f->linesize[1] + 2 * x + 1];
                }
            break;
        case AV_PIX_FMT_YUV420P10LE:
            copy_plane10(dy, w, f->data[0], f->linesize[0], w, h);
            copy_plane10(du, cw, f->data[1], f->linesize[1], cw, ch);
            copy_plane10(dv, cw, f->data[2], f->linesize[2], cw, ch);
            break;
        default:
            return JNI_FALSE;
    }
    return JNI_TRUE;
}

JNIEXPORT jlong JNICALL
Java_com_vicro_iptv_FfmpegVideoRenderer_00024NativeVideo_framePtsUs(JNIEnv *env, jclass cls,
        jlong handle) {
    VCtx *v = (VCtx *)(intptr_t)handle;
    return v ? (jlong)v->ptsUs : (jlong)INT64_MIN;
}
JNIEXPORT void JNICALL
Java_com_vicro_iptv_FfmpegVideoRenderer_00024NativeVideo_flush(JNIEnv *env, jclass cls,
        jlong handle) {
    VCtx *v = (VCtx *)(intptr_t)handle;
    if (v) { avcodec_flush_buffers(v->ctx); v->haveFrame = 0; }
}
JNIEXPORT void JNICALL
Java_com_vicro_iptv_FfmpegVideoRenderer_00024NativeVideo_release(JNIEnv *env, jclass cls,
        jlong handle) {
    VCtx *v = (VCtx *)(intptr_t)handle;
    if (!v) return;
    avcodec_free_context(&v->ctx);
    av_packet_free(&v->pkt);
    av_frame_free(&v->frame);
    free(v);
}

/* YUV420 (BT.601 limitado) -> RGBA en la Surface, escalado nearest al tamano
 * de la ventana manteniendo el cuadro completo (la vista ya da el aspecto). */
JNIEXPORT jboolean JNICALL
Java_com_vicro_iptv_FfmpegVideoRenderer_00024NativeVideo_renderYuv(JNIEnv *env, jclass cls,
        jobject yb, jobject ub, jobject vb, jint w, jint h,
        jint sy, jint su, jint sv, jobject surface) {
    const uint8_t *Y = (*env)->GetDirectBufferAddress(env, yb);
    const uint8_t *U = (*env)->GetDirectBufferAddress(env, ub);
    const uint8_t *V = (*env)->GetDirectBufferAddress(env, vb);
    if (!Y || !U || !V || !surface) return JNI_FALSE;
    ANativeWindow *win = ANativeWindow_fromSurface(env, surface);
    if (!win) return JNI_FALSE;
    ANativeWindow_setBuffersGeometry(win, w, h, WINDOW_FORMAT_RGBA_8888);
    ANativeWindow_Buffer buf;
    if (ANativeWindow_lock(win, &buf, NULL) != 0) { ANativeWindow_release(win); return JNI_FALSE; }
    int ow = buf.width, oh = buf.height;
    for (int y = 0; y < oh; y++) {
        int srcY = (int)((int64_t)y * h / oh);
        uint32_t *row = (uint32_t *)((uint8_t *)buf.bits + y * buf.stride * 4);
        const uint8_t *yrow = Y + srcY * sy;
        const uint8_t *urow = U + (srcY / 2) * su;
        const uint8_t *vrow = V + (srcY / 2) * sv;
        for (int x = 0; x < ow; x++) {
            int srcX = (int)((int64_t)x * w / ow);
            int yy = (yrow[srcX] - 16) * 76309;
            int uu = urow[srcX / 2] - 128;
            int vv = vrow[srcX / 2] - 128;
            int r = (yy + 104597 * vv) >> 16;
            int g = (yy - 25675 * uu - 53279 * vv) >> 16;
            int b = (yy + 132201 * uu) >> 16;
            r = r < 0 ? 0 : r > 255 ? 255 : r;
            g = g < 0 ? 0 : g > 255 ? 255 : g;
            b = b < 0 ? 0 : b > 255 ? 255 : b;
            row[x] = 0xFF000000u | ((uint32_t)b << 16) | ((uint32_t)g << 8) | (uint32_t)r;
        }
    }
    ANativeWindow_unlockAndPost(win);
    ANativeWindow_release(win);
    return JNI_TRUE;
}
