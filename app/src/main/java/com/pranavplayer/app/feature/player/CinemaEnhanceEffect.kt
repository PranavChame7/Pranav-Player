package com.pranavplayer.app.feature.player

import android.content.Context
import android.opengl.GLES20
import androidx.annotation.OptIn
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram

/**
 * Real-time GPU OpenGL ES 2.0 Sharpness & Clarity Enhancer for Media3 (`media3-effect`).
 * - **Sharpness (0f..1f):** Adaptive 5-tap Laplacian Unsharp Mask with highlight/shadow halo clamping
 *   so compressed 720p/1080p movies look razor-crisp without ringing artifacts.
 * - **Clarity (0f..1f):** Midtone micro-contrast & soft local contrast enhancement for cinematic depth.
 * Strictly no-op (`isNoOp == true`) when both sharpness and clarity are ~0.
 */
@OptIn(UnstableApi::class)
class CinemaEnhanceEffect(
    val sharpness: Float,
    val clarity: Float,
) : GlEffect {

    private val clampedSharpness = sharpness.coerceIn(0f, 1f)
    private val clampedClarity = clarity.coerceIn(0f, 1f)

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram =
        CinemaEnhanceShaderProgram(useHdr, clampedSharpness, clampedClarity)

    override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean =
        clampedSharpness < 0.01f && clampedClarity < 0.01f
}

@OptIn(UnstableApi::class)
private class CinemaEnhanceShaderProgram(
    useHdr: Boolean,
    private val sharpness: Float,
    private val clarity: Float,
) : BaseGlShaderProgram(useHdr, /* texturePoolCapacity = */ 1) {

    private val glProgram: GlProgram
    private var texelW: Float = 1f / 1920f
    private var texelH: Float = 1f / 1080f

    init {
        try {
            glProgram = GlProgram(VERTEX_SHADER, FRAGMENT_SHADER)
            glProgram.setBufferAttribute(
                "aFramePosition",
                GlUtil.getNormalizedCoordinateBounds(),
                GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE,
            )
            val identity = GlUtil.create4x4IdentityMatrix()
            glProgram.setFloatsUniform("uTransformationMatrix", identity)
            glProgram.setFloatsUniform("uTexTransformationMatrix", identity)
        } catch (e: Exception) {
            throw VideoFrameProcessingException(e)
        }
    }

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        texelW = 1f / inputWidth.coerceAtLeast(1).toFloat()
        texelH = 1f / inputHeight.coerceAtLeast(1).toFloat()
        return Size(inputWidth, inputHeight)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            glProgram.use()
            glProgram.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            glProgram.setFloatUniform("uTexelW", texelW)
            glProgram.setFloatUniform("uTexelH", texelH)
            glProgram.setFloatUniform("uSharpness", sharpness)
            glProgram.setFloatUniform("uClarity", clarity)
            glProgram.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e, presentationTimeUs)
        }
    }

    override fun release() {
        super.release()
        runCatching { glProgram.delete() }
    }

    companion object {
        private const val VERTEX_SHADER = """
            #version 100
            attribute vec4 aFramePosition;
            uniform mat4 uTransformationMatrix;
            uniform mat4 uTexTransformationMatrix;
            varying vec2 vTexSamplingCoord;
            void main() {
                gl_Position = uTransformationMatrix * aFramePosition;
                vec4 texCoord = vec4(aFramePosition.x * 0.5 + 0.5, aFramePosition.y * 0.5 + 0.5, 0.0, 1.0);
                vTexSamplingCoord = (uTexTransformationMatrix * texCoord).xy;
            }
        """

        private const val FRAGMENT_SHADER = """
            #version 100
            precision mediump float;
            uniform sampler2D uTexSampler;
            uniform float uTexelW;
            uniform float uTexelH;
            uniform float uSharpness;
            uniform float uClarity;
            varying vec2 vTexSamplingCoord;

            void main() {
                vec4 center = texture2D(uTexSampler, vTexSamplingCoord);
                vec3 rgb = center.rgb;

                if (uSharpness > 0.01) {
                    vec3 n = texture2D(uTexSampler, vTexSamplingCoord + vec2(0.0, uTexelH)).rgb;
                    vec3 s = texture2D(uTexSampler, vTexSamplingCoord - vec2(0.0, uTexelH)).rgb;
                    vec3 e = texture2D(uTexSampler, vTexSamplingCoord + vec2(uTexelW, 0.0)).rgb;
                    vec3 w = texture2D(uTexSampler, vTexSamplingCoord - vec2(uTexelW, 0.0)).rgb;
                    vec3 avg = (n + s + e + w) * 0.25;
                    vec3 detail = clamp(rgb - avg, vec3(-0.18), vec3(0.18));
                    rgb = rgb + detail * (uSharpness * 1.45);
                }

                if (uClarity > 0.01) {
                    vec2 step2 = vec2(uTexelW * 2.5, uTexelH * 2.5);
                    vec3 c1 = texture2D(uTexSampler, vTexSamplingCoord + vec2(step2.x, step2.y)).rgb;
                    vec3 c2 = texture2D(uTexSampler, vTexSamplingCoord + vec2(-step2.x, step2.y)).rgb;
                    vec3 c3 = texture2D(uTexSampler, vTexSamplingCoord + vec2(step2.x, -step2.y)).rgb;
                    vec3 c4 = texture2D(uTexSampler, vTexSamplingCoord + vec2(-step2.x, -step2.y)).rgb;
                    vec3 localAvg = (c1 + c2 + c3 + c4) * 0.25;
                    float luma = dot(rgb, vec3(0.299, 0.587, 0.114));
                    float midMask = 4.0 * luma * (1.0 - luma);
                    vec3 micro = clamp(rgb - localAvg, vec3(-0.22), vec3(0.22));
                    rgb = rgb + micro * (uClarity * 0.85 * (0.35 + 0.65 * midMask));
                    vec3 sCurve = rgb * rgb * (3.0 - 2.0 * rgb);
                    rgb = mix(rgb, sCurve, uClarity * 0.22);
                }

                gl_FragColor = vec4(clamp(rgb, 0.0, 1.0), center.a);
            }
        """
    }
}
