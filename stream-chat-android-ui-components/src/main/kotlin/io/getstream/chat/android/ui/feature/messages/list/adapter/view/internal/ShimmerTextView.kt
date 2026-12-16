/*
 * Copyright (c) 2014-2026 Stream.io Inc. All rights reserved.
 *
 * Licensed under the Stream License;
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *    https://github.com/GetStream/stream-chat-android/blob/main/LICENSE
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package io.getstream.chat.android.ui.feature.messages.list.adapter.view.internal

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Shader
import android.util.AttributeSet
import android.view.animation.LinearInterpolator
import androidx.appcompat.widget.AppCompatTextView
import androidx.core.graphics.ColorUtils

/** Time a highlight takes to sweep across the label. */
private const val SWEEP_DURATION_MS = 1500L

/** Half the width of the highlight, as a fraction of the label width. */
private const val HIGHLIGHT_HALF_WIDTH = 0.2f

/** Alpha of the label outside the highlight. */
private const val DIMMED_ALPHA = 0.4f

/**
 * A label with a highlight sweeping across its text while [isShimmering], in its text color.
 */
internal class ShimmerTextView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = android.R.attr.textViewStyle,
) : AppCompatTextView(context, attrs, defStyleAttr) {

    private val shaderMatrix = Matrix()
    private var sweep = 0f
    private var animator: ValueAnimator? = null
    private var gradient: LinearGradient? = null
    private var gradientWidth = 0
    private var gradientColor = 0

    /** Whether the highlight sweeps across the text. */
    var isShimmering: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            updateAnimation()
            invalidate()
        }

    override fun onDraw(canvas: Canvas) {
        if (isShimmering && width > 0) {
            val halfWidth = width * HIGHLIGHT_HALF_WIDTH
            shaderMatrix.setTranslate(-halfWidth + sweep * (width + 2 * halfWidth), 0f)
            paint.shader = gradient(halfWidth, currentTextColor).apply { setLocalMatrix(shaderMatrix) }
        } else {
            paint.shader = null
        }
        super.onDraw(canvas)
    }

    private fun gradient(halfWidth: Float, color: Int): LinearGradient {
        val cached = gradient
        if (cached != null && gradientWidth == width && gradientColor == color) return cached
        val dimmed = ColorUtils.setAlphaComponent(color, (DIMMED_ALPHA * Color.alpha(color)).toInt())
        return LinearGradient(
            -halfWidth,
            0f,
            halfWidth,
            0f,
            intArrayOf(dimmed, color, dimmed),
            null,
            Shader.TileMode.CLAMP,
        ).also {
            gradient = it
            gradientWidth = width
            gradientColor = color
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        updateAnimation()
    }

    override fun onDetachedFromWindow() {
        stopAnimation()
        super.onDetachedFromWindow()
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        updateAnimation()
    }

    private fun updateAnimation() {
        if (isShimmering && isAttachedToWindow && isShown) {
            if (animator == null) {
                animator = ValueAnimator.ofFloat(0f, 1f).apply {
                    duration = SWEEP_DURATION_MS
                    interpolator = LinearInterpolator()
                    repeatCount = ValueAnimator.INFINITE
                    addUpdateListener {
                        sweep = it.animatedValue as Float
                        invalidate()
                    }
                    start()
                }
            }
        } else {
            stopAnimation()
        }
    }

    private fun stopAnimation() {
        animator?.cancel()
        animator = null
        sweep = 0f
    }
}
