package com.luvex.player;

import android.content.Context;
import android.graphics.SurfaceTexture;
import android.opengl.GLES11Ext;
import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.opengl.Matrix;
import android.util.AttributeSet;
import android.view.Surface;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

public class VideoGLView extends GLSurfaceView {

    public interface SurfaceReadyListener {
        void onSurfaceReady(Surface surface, SurfaceTexture surfaceTexture);
    }

    private final VideoRenderer renderer;
    private SurfaceReadyListener listener;

    public volatile float brightness = 0f;
    public volatile float contrast = 0f;
    public volatile float saturation = 0f;
    public volatile float shadows = 0f;
    public volatile float whites = 0f;
    public volatile float blacks = 0f;
    public volatile float temperature = 0f;
    public volatile float tint = 0f;
    public volatile float fade = 0f;
    public volatile float vignette = 0f;
    public volatile float grain = 0f;
    public volatile float vibrance = 0f;
    public volatile float sharpness = 0f;
    public volatile float clarity = 0f;
    public volatile float autoCorrect = 0f;
    public volatile float colorCorrect = 0f;
    public volatile float hslHue = 0f;
    public volatile float hslSat = 0f;
    public volatile float hslLight = 0f;
    public volatile float curveRGB = 0f;
    public volatile float curveR = 0f;
    public volatile float curveG = 0f;
    public volatile float curveB = 0f;
    public volatile int filterPreset = 0; // 0..19

    private int videoW = 16;
    private int videoH = 9;
    private int viewW = 16;
    private int viewH = 9;
    private int aspectMode = 0;

    public VideoGLView(Context context) {
        this(context, null);
    }

    public VideoGLView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setEGLContextClientVersion(2);
        renderer = new VideoRenderer();
        setRenderer(renderer);
        setRenderMode(RENDERMODE_WHEN_DIRTY);
    }

    public void setSurfaceReadyListener(SurfaceReadyListener l) {
        this.listener = l;
    }

    public void setVideoSize(int w, int h) {
        if (w > 0 && h > 0) {
            videoW = w;
            videoH = h;
            requestRender();
        }
    }

    public void setAspectMode(int mode) {
        this.aspectMode = mode;
        requestRender();
    }

    public void resetAllAdjustments() {
        brightness = 0f;
        contrast = 0f;
        saturation = 0f;
        shadows = 0f;
        whites = 0f;
        blacks = 0f;
        temperature = 0f;
        tint = 0f;
        fade = 0f;
        vignette = 0f;
        grain = 0f;
        vibrance = 0f;
        sharpness = 0f;
        clarity = 0f;
        autoCorrect = 0f;
        colorCorrect = 0f;
        hslHue = 0f;
        hslSat = 0f;
        hslLight = 0f;
        curveRGB = 0f;
        curveR = 0f;
        curveG = 0f;
        curveB = 0f;
        filterPreset = 0;
        requestRender();
    }

    private static final String VERTEX_SHADER =
            "attribute vec4 aPosition;\n" +
            "attribute vec4 aTexCoord;\n" +
            "uniform mat4 uTexMatrix;\n" +
            "uniform mat4 uMvpMatrix;\n" +
            "varying vec2 vTexCoord;\n" +
            "void main() {\n" +
            "  gl_Position = uMvpMatrix * aPosition;\n" +
            "  vTexCoord = (uTexMatrix * aTexCoord).xy;\n" +
            "}\n";

    private static final String FRAGMENT_SHADER =
            "#extension GL_OES_EGL_image_external : require\n" +
            "precision mediump float;\n" +
            "varying vec2 vTexCoord;\n" +
            "uniform samplerExternalOES sTexture;\n" +
            "uniform vec2 uTexel;\n" +
            "uniform float uBright, uContrast, uSat, uShadows, uWhites, uBlacks;\n" +
            "uniform float uTemp, uTint, uFade, uVignette, uGrain, uVibrance;\n" +
            "uniform float uSharp, uClarity, uAuto, uColorFix;\n" +
            "uniform float uHslHue, uHslSat, uHslLight;\n" +
            "uniform float uCurveRGB, uCurveR, uCurveG, uCurveB;\n" +
            "uniform float uTime;\n" +
            "uniform int uPreset;\n" +
            "\n" +
            "vec3 rgb2hsl(vec3 c) {\n" +
            "  float maxc = max(max(c.r, c.g), c.b);\n" +
            "  float minc = min(min(c.r, c.g), c.b);\n" +
            "  float l = (maxc + minc) * 0.5;\n" +
            "  float s = 0.0;\n" +
            "  float h = 0.0;\n" +
            "  if (maxc != minc) {\n" +
            "    float d = maxc - minc;\n" +
            "    s = l > 0.5 ? d / (2.0 - maxc - minc) : d / (maxc + minc);\n" +
            "    if (maxc == c.r) h = (c.g - c.b) / d + (c.g < c.b ? 6.0 : 0.0);\n" +
            "    else if (maxc == c.g) h = (c.b - c.r) / d + 2.0;\n" +
            "    else h = (c.r - c.g) / d + 4.0;\n" +
            "    h /= 6.0;\n" +
            "  }\n" +
            "  return vec3(h, s, l);\n" +
            "}\n" +
            "float hue2rgb(float p, float q, float t) {\n" +
            "  if (t < 0.0) t += 1.0;\n" +
            "  if (t > 1.0) t -= 1.0;\n" +
            "  if (t < 1.0/6.0) return p + (q - p) * 6.0 * t;\n" +
            "  if (t < 0.5) return q;\n" +
            "  if (t < 2.0/3.0) return p + (q - p) * (2.0/3.0 - t) * 6.0;\n" +
            "  return p;\n" +
            "}\n" +
            "vec3 hsl2rgb(vec3 hsl) {\n" +
            "  if (hsl.y == 0.0) return vec3(hsl.z);\n" +
            "  float q = hsl.z < 0.5 ? hsl.z * (1.0 + hsl.y) : hsl.z + hsl.y - hsl.z * hsl.y;\n" +
            "  float p = 2.0 * hsl.z - q;\n" +
            "  return vec3(hue2rgb(p,q,hsl.x+1.0/3.0), hue2rgb(p,q,hsl.x), hue2rgb(p,q,hsl.x-1.0/3.0));\n" +
            "}\n" +
            "\n" +
            "vec3 applyPreset(vec3 c, int p) {\n" +
            "  float g = dot(c, vec3(0.299, 0.587, 0.114));\n" +
            "  if (p == 1) { c = (c - 0.5) * 1.15 + 0.5; c += vec3(-0.04, 0.03, 0.06); }\n" +
            "  else if (p == 2) { c = mix(vec3(0.0, 0.08, 0.12), vec3(1.06, 0.94, 0.82), c); c = (c - 0.5) * 1.18 + 0.5; }\n" +
            "  else if (p == 3) { c.r -= 0.06; c.b += 0.12; c = (c - 0.5) * 1.12 + 0.5; }\n" +
            "  else if (p == 4) { c = mix(vec3(g), c, 0.45); c = (c - 0.5) * 1.25 + 0.5; c.b += 0.06; }\n" +
            "  else if (p == 5) { c = (c - 0.5) * 1.24 + 0.5; c.r += 0.09 * (1.0 - g); c.g += 0.07 * g; c.b += 0.12; }\n" +
            "  else if (p == 6) { c = (c - 0.5) * 1.22 + 0.5; c += vec3(0.08, 0.03, -0.09); }\n" +
            "  else if (p == 7) { c = mix(vec3(g), c, 0.72); c += vec3(0.10, 0.06, -0.06); }\n" +
            "  else if (p == 8) { c.r += 0.08; c.g += 0.03; c.b -= 0.07; c = mix(vec3(g), c, 1.15); }\n" +
            "  else if (p == 9) { c += vec3(0.09, 0.07, 0.01); c = (c - 0.5) * 1.10 + 0.5; }\n" +
            "  else if (p == 10) { c.r += 0.11; c.g -= 0.02; c.b += 0.02; c = (c - 0.5) * 1.14 + 0.5; }\n" +
            "  else if (p == 11) { c.r -= 0.05; c.b += 0.09; }\n" +
            "  else if (p == 12) { c = mix(vec3(g), c, 0.35); c = (c - 0.5) * 1.18 + 0.5; }\n" +
            "  else if (p == 13) { c += vec3(0.03, 0.05, 0.09); }\n" +
            "  else if (p == 14) { c = mix(vec3(g), c, 1.32); c += vec3(-0.02, 0.06, 0.09); }\n" +
            "  else if (p == 15) { c = c * 0.84 + vec3(0.08, 0.09, 0.05); }\n" +
            "  else if (p == 16) { c = mix(vec3(g), c, 0.30); c = (c - 0.5) * 1.32 + 0.46; c.r += 0.03; }\n" +
            "  else if (p == 17) { c.r += 0.10; c.g -= 0.05; c.b += 0.06; c = (c - 0.5) * 1.16 + 0.5; }\n" +
            "  else if (p == 18) { c = vec3((g - 0.5) * 1.28 + 0.5); }\n" +
            "  else if (p == 19) { c += vec3(0.06, 0.05, 0.06); c = mix(vec3(g), c, 0.85); }\n" +
            "  else if (p == 20) { c = mix(vec3(g), c, 1.18); c = (c - 0.5) * 1.18 + 0.5; }\n" +
            "  else if (p == 21) { c = mix(vec3(g), c, 1.14); c = (c - 0.5) * 1.10 + 0.52; }\n" +
            "  return c;\n" +
            "}\n" +
            "\n" +
            "void main() {\n" +
            "  vec3 c = texture2D(sTexture, vTexCoord).rgb;\n" +
            "  if (uSharp > 0.01 || uClarity > 0.01 || uPreset == 20 || uPreset == 21) {\n" +
            "    vec3 n = texture2D(sTexture, vTexCoord + vec2(0.0, uTexel.y)).rgb;\n" +
            "    vec3 s = texture2D(sTexture, vTexCoord - vec2(0.0, uTexel.y)).rgb;\n" +
            "    vec3 e = texture2D(sTexture, vTexCoord + vec2(uTexel.x, 0.0)).rgb;\n" +
            "    vec3 w = texture2D(sTexture, vTexCoord - vec2(uTexel.x, 0.0)).rgb;\n" +
            "    vec3 blur = (n + s + e + w) * 0.25;\n" +
            "    float pSharp = (uPreset == 20) ? 0.75 : ((uPreset == 21) ? 0.45 : 0.0);\n" +
            "    c += (c - blur) * (uSharp * 1.4 + uClarity * 0.65 + pSharp);\n" +
            "  }\n" +
            "  if (uPreset > 0) c = applyPreset(c, uPreset);\n" +
            "  float effBright = uBright + uAuto * 0.04;\n" +
            "  float effContrast = uContrast + uAuto * 0.14 + uClarity * 0.12;\n" +
            "  float effSat = uSat + uAuto * 0.12 + uColorFix * 0.18;\n" +
            "  c += effBright * 0.35;\n" +
            "  c = (c - 0.5) * (1.0 + effContrast * 0.8) + 0.5;\n" +
            "  float lum = dot(c, vec3(0.299, 0.587, 0.114));\n" +
            "  c += uShadows * 0.3 * (1.0 - lum) * (1.0 - lum);\n" +
            "  c += uWhites * 0.28 * lum * lum;\n" +
            "  c -= uBlacks * 0.22 * (1.0 - lum);\n" +
            "  c.r += uTemp * 0.14 + uColorFix * 0.02;\n" +
            "  c.b -= uTemp * 0.14;\n" +
            "  c.g += uTint * 0.10;\n" +
            "  float maxc = max(max(c.r, c.g), c.b);\n" +
            "  float minc = min(min(c.r, c.g), c.b);\n" +
            "  float satAmt = 1.0 + effSat + uVibrance * (1.0 - (maxc - minc)) * 0.6;\n" +
            "  lum = dot(c, vec3(0.299, 0.587, 0.114));\n" +
            "  c = mix(vec3(lum), c, max(0.0, satAmt));\n" +
            "  if (abs(uHslHue) > 0.005 || abs(uHslSat) > 0.005 || abs(uHslLight) > 0.005) {\n" +
            "    vec3 hsl = rgb2hsl(clamp(c, 0.0, 1.0));\n" +
            "    hsl.x = fract(hsl.x + uHslHue * 0.25);\n" +
            "    hsl.y = clamp(hsl.y * (1.0 + uHslSat), 0.0, 1.0);\n" +
            "    hsl.z = clamp(hsl.z + uHslLight * 0.25, 0.0, 1.0);\n" +
            "    c = hsl2rgb(hsl);\n" +
            "  }\n" +
            "  c = clamp(c, 0.0, 1.0);\n" +
            "  c = mix(c, c * c * (3.0 - 2.0 * c), clamp(uCurveRGB, -0.8, 1.0));\n" +
            "  c.r = pow(c.r, max(0.35, 1.0 - uCurveR * 0.45));\n" +
            "  c.g = pow(c.g, max(0.35, 1.0 - uCurveG * 0.45));\n" +
            "  c.b = pow(c.b, max(0.35, 1.0 - uCurveB * 0.45));\n" +
            "  c = mix(c, vec3(0.12, 0.12, 0.13) + c * 0.78, uFade * 0.7);\n" +
            "  if (uVignette > 0.005) {\n" +
            "    float d = distance(vTexCoord, vec2(0.5, 0.5));\n" +
            "    c *= smoothstep(0.9, 0.25, d * (0.6 + uVignette * 0.75));\n" +
            "  }\n" +
            "  if (uGrain > 0.005) {\n" +
            "    float noise = fract(sin(dot(vTexCoord * 100.0 + uTime, vec2(12.9898, 78.233))) * 43758.5453);\n" +
            "    c += (noise - 0.5) * uGrain * 0.18;\n" +
            "  }\n" +
            "  gl_FragColor = vec4(clamp(c, 0.0, 1.0), 1.0);\n" +
            "}\n";

    class VideoRenderer implements GLSurfaceView.Renderer, SurfaceTexture.OnFrameAvailableListener {
        private final float[] coords = {
                -1f, -1f, 0f, 0f,
                 1f, -1f, 1f, 0f,
                -1f,  1f, 0f, 1f,
                 1f,  1f, 1f, 1f
        };
        private final FloatBuffer vertexBuffer;
        private final float[] texMatrix = new float[16];
        private final float[] mvpMatrix = new float[16];
        private int program;
        private int texId;
        private SurfaceTexture surfaceTexture;
        private boolean frameAvailable = false;
        private long startMs = System.currentTimeMillis();

        VideoRenderer() {
            vertexBuffer = ByteBuffer.allocateDirect(coords.length * 4)
                    .order(ByteOrder.nativeOrder()).asFloatBuffer();
            vertexBuffer.put(coords).position(0);
            Matrix.setIdentityM(texMatrix, 0);
            Matrix.setIdentityM(mvpMatrix, 0);
        }

        @Override
        public void onSurfaceCreated(GL10 gl, EGLConfig config) {
            int vs = loadShader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER);
            int fs = loadShader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER);
            program = GLES20.glCreateProgram();
            GLES20.glAttachShader(program, vs);
            GLES20.glAttachShader(program, fs);
            GLES20.glLinkProgram(program);

            int[] tex = new int[1];
            GLES20.glGenTextures(1, tex, 0);
            texId = tex[0];
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texId);
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);

            surfaceTexture = new SurfaceTexture(texId);
            surfaceTexture.setOnFrameAvailableListener(this);
            final Surface surf = new Surface(surfaceTexture);
            final SurfaceTexture stRef = surfaceTexture;
            post(new Runnable() {
                @Override
                public void run() {
                    if (listener != null) listener.onSurfaceReady(surf, stRef);
                }
            });
        }

        @Override
        public void onSurfaceChanged(GL10 gl, int width, int height) {
            viewW = Math.max(1, width);
            viewH = Math.max(1, height);
            GLES20.glViewport(0, 0, viewW, viewH);
        }

        @Override
        public void onDrawFrame(GL10 gl) {
            synchronized (this) {
                if (frameAvailable) {
                    surfaceTexture.updateTexImage();
                    surfaceTexture.getTransformMatrix(texMatrix);
                    frameAvailable = false;
                }
            }

            GLES20.glClearColor(0f, 0f, 0f, 1f);
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
            GLES20.glUseProgram(program);

            float targetAspect = (float) videoW / (float) videoH;
            if (aspectMode == 2) targetAspect = 16f / 9f;
            else if (aspectMode == 3) targetAspect = 21f / 9f;

            float viewAspect = (float) viewW / (float) viewH;
            float sx = 1f, sy = 1f;
            if (aspectMode == 1) {
                if (targetAspect > viewAspect) sx = targetAspect / viewAspect;
                else sy = viewAspect / targetAspect;
            } else {
                if (targetAspect > viewAspect) sy = viewAspect / targetAspect;
                else sx = targetAspect / viewAspect;
            }
            Matrix.setIdentityM(mvpMatrix, 0);
            Matrix.scaleM(mvpMatrix, 0, sx, sy, 1f);

            int aPos = GLES20.glGetAttribLocation(program, "aPosition");
            int aTex = GLES20.glGetAttribLocation(program, "aTexCoord");
            vertexBuffer.position(0);
            GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 16, vertexBuffer);
            GLES20.glEnableVertexAttribArray(aPos);
            vertexBuffer.position(2);
            GLES20.glVertexAttribPointer(aTex, 2, GLES20.GL_FLOAT, false, 16, vertexBuffer);
            GLES20.glEnableVertexAttribArray(aTex);

            GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(program, "uTexMatrix"), 1, false, texMatrix, 0);
            GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(program, "uMvpMatrix"), 1, false, mvpMatrix, 0);
            GLES20.glUniform2f(GLES20.glGetUniformLocation(program, "uTexel"), 1f / Math.max(1, videoW), 1f / Math.max(1, videoH));

            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uBright"), brightness);
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uContrast"), contrast);
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uSat"), saturation);
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uShadows"), shadows);
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uWhites"), whites);
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uBlacks"), blacks);
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uTemp"), temperature);
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uTint"), tint);
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uFade"), fade);
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uVignette"), vignette);
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uGrain"), grain);
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uVibrance"), vibrance);
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uSharp"), sharpness);
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uClarity"), clarity);
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uAuto"), autoCorrect);
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uColorFix"), colorCorrect);
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uHslHue"), hslHue);
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uHslSat"), hslSat);
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uHslLight"), hslLight);
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uCurveRGB"), curveRGB);
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uCurveR"), curveR);
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uCurveG"), curveG);
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uCurveB"), curveB);
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uTime"), ((System.currentTimeMillis() - startMs) % 10000L) / 1000f);
            GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "uPreset"), filterPreset);

            GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texId);
            GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "sTexture"), 0);
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
        }

        @Override
        public synchronized void onFrameAvailable(SurfaceTexture st) {
            frameAvailable = true;
            requestRender();
        }

        private int loadShader(int type, String src) {
            int s = GLES20.glCreateShader(type);
            GLES20.glShaderSource(s, src);
            GLES20.glCompileShader(s);
            return s;
        }
    }
}
