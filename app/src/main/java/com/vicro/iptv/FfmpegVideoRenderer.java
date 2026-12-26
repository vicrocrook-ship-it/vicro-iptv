package com.vicro.iptv;
import android.os.Handler;
import android.util.Log;
import android.view.Surface;
import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.MimeTypes;
import androidx.media3.decoder.CryptoConfig;
import androidx.media3.decoder.Decoder;
import androidx.media3.decoder.DecoderException;
import androidx.media3.decoder.DecoderInputBuffer;
import androidx.media3.decoder.DecoderOutputBuffer;
import androidx.media3.decoder.SimpleDecoder;
import androidx.media3.decoder.VideoDecoderOutputBuffer;
import androidx.media3.exoplayer.RendererCapabilities;
import androidx.media3.exoplayer.video.DecoderVideoRenderer;
import androidx.media3.exoplayer.video.VideoRendererEventListener;
import java.nio.ByteBuffer;

/**
 * v2.9: decodificador de VIDEO por software (FFmpeg) como ÚLTIMO respaldo.
 * Va DESPUÉS de MediaCodec y de la extensión de audio: si el equipo decodifica
 * por hardware, manda el hardware y esto ni se usa. Solo entra cuando el
 * dispositivo no ofrece decodificador compatible. La biblioteca propia de
 * vídeo compila MPEG-1/2; otros códecs quedan a cargo de MediaCodec.
 * Automático, sin seleccionar nada. Sin precarga: una sola conexión.
 */
public class FfmpegVideoRenderer extends DecoderVideoRenderer {
    private static final String TAG = "VicroFFmpeg";
    public FfmpegVideoRenderer(long allowedJoiningTimeMs, Handler handler,
            VideoRendererEventListener listener) {
        super(allowedJoiningTimeMs, handler, listener, 50);
    }
    @Override public String getName() { return "VicroFfmpegVideoRenderer"; }

    static String codecFor(String mime) {
        if (mime == null) return null;
        switch (mime.toLowerCase(java.util.Locale.ROOT)) {
            // Algunos extractores MPEG-TS exponen distintas variantes del MIME MPEG-2.
            case MimeTypes.VIDEO_MPEG2:
            case "video/mpeg":
            case "video/mpeg2video":
            case "video/mp2v": return "mpeg2video";
            case MimeTypes.VIDEO_MP4V: return "mpeg4";
            case "video/wvc1": return "vc1";
            case MimeTypes.VIDEO_H265: return "hevc";
            case MimeTypes.VIDEO_H264: return "h264";
            default: return null;
        }
    }
    @Override public int supportsFormat(Format format) {
        String mime = format.sampleMimeType;
        String codec = codecFor(mime);
        Log.i(TAG, "supportsFormat: mime=" + mime + ", codecs=" + format.codecs + ", mapped=" + codec);
        if (codec == null) {
            Log.w(TAG, "Formato MIME no contemplado: " + mime);
            return RendererCapabilities.create(C.FORMAT_UNSUPPORTED_TYPE);
        }
        boolean nativeSupported = NativeVideo.supportsCodec(codec);
        Log.i(TAG, "FFmpeg native codec " + codec + " supported=" + nativeSupported);
        if (!nativeSupported)
            return RendererCapabilities.create(C.FORMAT_UNSUPPORTED_SUBTYPE);
        return RendererCapabilities.create(C.FORMAT_HANDLED,
            RendererCapabilities.ADAPTIVE_NOT_SEAMLESS,
            RendererCapabilities.TUNNELING_NOT_SUPPORTED,
            RendererCapabilities.HARDWARE_ACCELERATION_NOT_SUPPORTED,
            RendererCapabilities.DECODER_SUPPORT_FALLBACK);
    }
    @Override public int supportsMixedMimeTypeAdaptation() {
        return RendererCapabilities.ADAPTIVE_NOT_SEAMLESS;
    }
    @Override protected Decoder<DecoderInputBuffer, VideoDecoderOutputBuffer, DecoderException>
            createDecoder(Format format, CryptoConfig cryptoConfig) throws DecoderException {
        String codec = codecFor(format.sampleMimeType);
        Log.i(TAG, "createDecoder: mime=" + format.sampleMimeType + ", codec=" + codec);
        if (codec == null) throw new DecoderException("Códec no soportado: " + format.sampleMimeType);
        byte[] extra = null;
        if (format.initializationData != null && !format.initializationData.isEmpty()) {
            int total = 0;
            for (byte[] d : format.initializationData) total += d.length;
            extra = new byte[total];
            int off = 0;
            for (byte[] d : format.initializationData) {
                System.arraycopy(d, 0, extra, off, d.length); off += d.length;
            }
        }
        return new FfmpegVideoDecoder(codec, extra);
    }
    @Override protected void renderOutputBufferToSurface(
            VideoDecoderOutputBuffer buffer, Surface surface) throws DecoderException {
        if (!NativeVideo.renderYuv(buffer.yuvPlanes[0], buffer.yuvPlanes[1], buffer.yuvPlanes[2],
                buffer.width, buffer.height,
                buffer.yuvStrides[0], buffer.yuvStrides[1], buffer.yuvStrides[2], surface))
            throw new DecoderException("No se pudo dibujar el cuadro en pantalla");
    }
    @Override protected void setDecoderOutputMode(int outputMode) { /* siempre YUV a Surface */ }

    static class FfmpegVideoDecoder
            extends SimpleDecoder<DecoderInputBuffer, VideoDecoderOutputBuffer, DecoderException>
            implements DecoderOutputBuffer.Owner<VideoDecoderOutputBuffer> {
        @Override public String getName() { return "VicroFfmpegVideoDecoder"; }
        @Override public void releaseOutputBuffer(VideoDecoderOutputBuffer buffer) {
            super.releaseOutputBuffer(buffer);
        }
        private long ctx;
        private final int[] meta = new int[6]; // w,h,strideY,strideU,strideV,format
        FfmpegVideoDecoder(String codec, byte[] extra) throws DecoderException {
            super(new DecoderInputBuffer[8], new VideoDecoderOutputBuffer[8]);
            setInitialInputBufferSize(1024 * 1024);
            ctx = NativeVideo.init(codec, extra);
            Log.i(TAG, "FFmpeg init codec=" + codec + ", context=" + ctx);
            if (ctx == 0) throw new DecoderException("FFmpeg no pudo abrir " + codec);
        }
        @Override protected DecoderInputBuffer createInputBuffer() {
            return new DecoderInputBuffer(DecoderInputBuffer.BUFFER_REPLACEMENT_MODE_DIRECT);
        }
        @Override protected VideoDecoderOutputBuffer createOutputBuffer() {
            return new VideoDecoderOutputBuffer(this);
        }
        @Override protected DecoderException createUnexpectedDecodeException(Throwable e) {
            return new DecoderException("Error decodificando video", e);
        }
        @Override protected DecoderException decode(
                DecoderInputBuffer input, VideoDecoderOutputBuffer output, boolean reset) {
            if (reset) NativeVideo.flush(ctx);
            int r = -1;
            if (input.isEndOfStream()) {
                r = NativeVideo.decode(ctx, null, 0, input.timeUs, meta);
                if (r <= 0) { output.addFlag(C.BUFFER_FLAG_END_OF_STREAM); return null; }
            } else {
                ByteBuffer data = input.data;
                if (data == null || data.remaining() == 0) {
                    output.shouldBeSkipped = true; output.timeUs = input.timeUs; return null;
                }
                // Respeta la posición actual: JNI obtiene la dirección base del buffer directo.
                ByteBuffer packet = data.slice();
                r = NativeVideo.decode(ctx, packet, packet.remaining(), input.timeUs, meta);
                if (r < 0) return new DecoderException("FFmpeg no pudo decodificar el cuadro");
                if (r == 0) { // necesita más paquetes (reorden B): cuadro saltado, sigue
                    output.shouldBeSkipped = true; output.timeUs = input.timeUs; return null;
                }
            }
            int w = meta[0], h = meta[1];
            if (w <= 0 || h <= 0) { output.shouldBeSkipped = true; output.timeUs = input.timeUs; return null; }
            output.initForYuvFrame(w, h, meta[2], meta[3], meta[4]);
            if (!NativeVideo.copyFrame(ctx, output.yuvPlanes[0], output.yuvPlanes[1], output.yuvPlanes[2]))
                return new DecoderException("No se pudo copiar el cuadro decodificado");
            output.timeUs = NativeVideo.framePtsUs(ctx);
            if (output.timeUs == Long.MIN_VALUE) output.timeUs = input.timeUs;
            return null;
        }
        @Override public void release() {
            super.release();
            if (ctx != 0) { NativeVideo.release(ctx); ctx = 0; }
        }
    }

    /** JNI propio enlazado a libvicro_video.so; audio mantiene su biblioteca independiente. */
    static class NativeVideo {
        private static boolean loaded, tried;
        static synchronized boolean available() {
            if (!tried) {
                tried = true;
                try {
                    System.loadLibrary("vicro_video"); // FFmpeg propio con decodificador MPEG-1/2 de vídeo
                    loaded = true;
                    Log.i(TAG, "Biblioteca libvicro_video.so cargada correctamente");
                } catch (Throwable t) {
                    loaded = false;
                    Log.e(TAG, "No se pudo cargar libvicro_video.so", t);
                }
            }
            return loaded;
        }
        static boolean supportsCodec(String codec) {
            if (!available() || codec == null) return false;
            try {
                boolean supported = nativeSupportsCodec(codec);
                Log.i(TAG, "nativeSupportsCodec(" + codec + ")=" + supported);
                return supported;
            } catch (Throwable error) {
                Log.e(TAG, "Falló JNI al consultar el códec " + codec, error);
                return false;
            }
        }
        static native boolean nativeSupportsCodec(String codec);
        static native long init(String codec, byte[] extra);
        static native int decode(long ctx, ByteBuffer data, int size, long ptsUs, int[] meta);
        static native boolean copyFrame(long ctx, ByteBuffer y, ByteBuffer u, ByteBuffer v);
        static native long framePtsUs(long ctx);
        static native void flush(long ctx);
        static native void release(long ctx);
        static native boolean renderYuv(ByteBuffer y, ByteBuffer u, ByteBuffer v,
            int w, int h, int sy, int su, int sv, Surface surface);
    }
}
