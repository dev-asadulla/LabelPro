package com.example.core

import com.example.data.model.LabelCodeMode
import com.example.data.model.LabelElementPosition
import com.example.data.model.LabelFooterAlign
import com.example.data.model.LabelPresets
import com.example.data.model.LabelTemplate
import kotlin.math.max
import kotlin.math.min

/**
 * Pure Kotlin rectangle (no android.graphics dependency) so layout math is
 * identical between Compose preview, PDF renderer, and JVM unit tests.
 */
data class LabelRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f

    fun overlaps(other: LabelRect, epsilon: Float = 0.01f): Boolean =
        left < other.right - epsilon &&
            right > other.left + epsilon &&
            top < other.bottom - epsilon &&
            bottom > other.top + epsilon
}

data class LabelMarginsMm(
    val top: Float,
    val bottom: Float,
    val left: Float,
    val right: Float,
    val innerPadding: Float,
    val elementGap: Float
)

data class LabelLayoutSpec(
    val totalWidthMm: Float,
    val totalHeightMm: Float,
    val marginsMm: LabelMarginsMm,
    val contentRect: LabelRect,
    val headerRect: LabelRect?,
    val bodyRect: LabelRect,
    val barcodeRect: LabelRect?,
    val barcodeImageRect: LabelRect?,
    val qrRect: LabelRect?,
    val footerRect: LabelRect?,
    val codeMode: LabelCodeMode,
    val footerAlign: LabelFooterAlign,
    val hasHeaderBand: Boolean,
    val hasFooterBand: Boolean
)

/**
 * Single deterministic layout calculator used identically by BOTH
 * [com.example.ui.components.LabelPreviewCard] and [PdfEngine].
 *
 * All coordinates returned are in **normalized label space (0..widthMm, 0..heightMm)**,
 * so callers simply multiply by their scale factor (`pxPerMm` or `PT_PER_MM`) for an
 * exact pixel-for-pixel match between live preview and exported PDF.
 */
object LabelLayoutEngine {

    fun defaultMarginsMm(widthMm: Float, heightMm: Float, spacingScale: Float = 1f): LabelMarginsMm {
        val minDim = min(widthMm, heightMm)
        val baseMargin = (minDim * 0.055f).coerceIn(1.2f, 3.8f) * spacingScale
        val pad = (minDim * 0.025f).coerceIn(0.6f, 2.0f) * spacingScale
        val gap = (minDim * 0.032f).coerceIn(0.8f, 2.2f) * spacingScale
        return LabelMarginsMm(
            top = baseMargin,
            bottom = baseMargin,
            left = baseMargin,
            right = baseMargin,
            innerPadding = pad,
            elementGap = gap
        )
    }

    fun resolveMargins(template: LabelTemplate, widthMm: Float, heightMm: Float): LabelMarginsMm {
        val preset = LabelPresets.resolve(template.stylePreset)
        val def = defaultMarginsMm(widthMm, heightMm, preset.spacingScale)
        val maxM = min(widthMm, heightMm) * 0.25f
        fun pick(v: Double, fallback: Float): Float =
            if (v >= 0.0) v.toFloat().coerceIn(0f, maxM) else fallback
        return LabelMarginsMm(
            top = pick(template.marginTopMm, def.top),
            bottom = pick(template.marginBottomMm, def.bottom),
            left = pick(template.marginLeftMm, def.left),
            right = pick(template.marginRightMm, def.right),
            innerPadding = if (template.innerPaddingMm >= 0.0) template.innerPaddingMm.toFloat().coerceIn(0f, maxM * 0.6f) else def.innerPadding,
            elementGap = if (template.elementGapMm >= 0.0) template.elementGapMm.toFloat().coerceIn(0f, maxM * 0.6f) else def.elementGap
        )
    }

    fun compute(
        template: LabelTemplate,
        hasHeader: Boolean,
        hasFooter: Boolean
    ): LabelLayoutSpec {
        val w = template.widthMm.coerceIn(15L, 210L).toFloat()
        val h = template.heightMm.coerceIn(10L, 297L).toFloat()
        val preset = LabelPresets.resolve(template.stylePreset)
        val margins = resolveMargins(template, w, h)
        val codeMode = template.effectiveCodeMode()
        val barcodePos = LabelElementPosition.fromRaw(template.barcodePosition)
        val qrPos = LabelElementPosition.fromRaw(template.qrPosition)
        val footerAlign = LabelFooterAlign.fromRaw(template.footerAlign)

        val contentLeft = margins.left
        val contentRight = (w - margins.right).coerceAtLeast(contentLeft + 6f)
        val contentTop = margins.top
        val contentBottom = (h - margins.bottom).coerceAtLeast(contentTop + 5f)
        val contentRect = LabelRect(contentLeft, contentTop, contentRight, contentBottom)

        val gap = margins.elementGap.coerceAtMost(contentRect.height * 0.08f)

        // 1. Header region (strictly reserved top slice)
        val headerH = if (hasHeader) {
            (h * 0.145f).coerceIn(3.2f, 9.5f).coerceAtMost(contentRect.height * 0.24f)
        } else 0f

        val headerRect = if (hasHeader) {
            LabelRect(contentLeft, contentTop, contentRight, contentTop + headerH)
        } else null

        // 2. Footer region (strictly reserved bottom slice — never overlaps barcode/QR)
        val footerH = if (hasFooter) {
            (h * 0.125f).coerceIn(2.8f, 8.5f).coerceAtMost(contentRect.height * 0.22f)
        } else 0f

        val footerRect = if (hasFooter) {
            LabelRect(contentLeft, contentBottom - footerH, contentRight, contentBottom)
        } else null

        val midTop = (headerRect?.bottom?.plus(gap) ?: contentTop)
        val midBottom = (footerRect?.top?.minus(gap) ?: contentBottom).coerceAtLeast(midTop + 4f)
        val midRect = LabelRect(contentLeft, midTop, contentRight, midBottom)

        // 3. Partition middle region cleanly into body + barcode + QR with ZERO overlaps
        val wantBarcode = codeMode == LabelCodeMode.BARCODE_ONLY || codeMode == LabelCodeMode.BOTH
        val wantQr = codeMode == LabelCodeMode.QR_ONLY || codeMode == LabelCodeMode.BOTH

        var work = midRect
        var barcodeSlot: LabelRect? = null
        var qrSlot: LabelRect? = null

        val effectiveBarcodeSide = when {
            !wantBarcode -> null
            else -> barcodePos
        }

        // Case A: Both barcode and QR request the exact same band (TOP/CENTER/BOTTOM) or side (LEFT/RIGHT)
        val shareHorizontalBand = wantBarcode && wantQr &&
            barcodePos == qrPos &&
            (barcodePos == LabelElementPosition.TOP ||
                barcodePos == LabelElementPosition.BOTTOM ||
                barcodePos == LabelElementPosition.CENTER)

        val shareVerticalBand = wantBarcode && wantQr &&
            barcodePos == qrPos &&
            (barcodePos == LabelElementPosition.LEFT ||
                barcodePos == LabelElementPosition.RIGHT)

        if (shareHorizontalBand) {
            val bandH = (midRect.height * 0.42f).coerceIn(5.0f, midRect.height * 0.54f)
            val bandRect = when (barcodePos) {
                LabelElementPosition.TOP -> {
                    val b = LabelRect(work.left, work.top, work.right, work.top + bandH)
                    work = LabelRect(work.left, (b.bottom + gap).coerceAtMost(work.bottom), work.right, work.bottom)
                    b
                }
                LabelElementPosition.CENTER -> {
                    val bTop = work.top + (work.height - bandH) * 0.52f
                    val b = LabelRect(work.left, bTop, work.right, bTop + bandH)
                    work = LabelRect(work.left, work.top, work.right, (b.top - gap).coerceAtLeast(work.top))
                    b
                }
                else -> {
                    val b = LabelRect(work.left, work.bottom - bandH, work.right, work.bottom)
                    work = LabelRect(work.left, work.top, work.right, (b.top - gap).coerceAtLeast(work.top))
                    b
                }
            }
            val qrSize = min(bandRect.height, bandRect.width * 0.30f).coerceAtLeast(3.5f)
            val barRight = (bandRect.right - qrSize - gap).coerceAtLeast(bandRect.left + 4f)
            barcodeSlot = LabelRect(bandRect.left, bandRect.top, barRight, bandRect.bottom)
            val qrLeft = barcodeSlot.right + gap
            val qrSide = min((bandRect.right - qrLeft).coerceAtLeast(1f), bandRect.height)
            val qrTop = bandRect.top + (bandRect.height - qrSide) / 2f
            qrSlot = LabelRect(bandRect.right - qrSide, qrTop, bandRect.right, qrTop + qrSide)
        } else if (shareVerticalBand) {
            val colW = (work.width * 0.42f).coerceIn(8f, work.width * 0.54f)
            val colRect = if (barcodePos == LabelElementPosition.LEFT) {
                val r = LabelRect(work.left, work.top, work.left + colW, work.bottom)
                work = LabelRect((r.right + gap).coerceAtMost(work.right), work.top, work.right, work.bottom)
                r
            } else {
                val r = LabelRect(work.right - colW, work.top, work.right, work.bottom)
                work = LabelRect(work.left, work.top, (r.left - gap).coerceAtLeast(work.left), work.bottom)
                r
            }
            val qrMaxSide = min(colRect.width, (colRect.height - gap) * 0.52f).coerceAtLeast(3f)
            val barBottom = (colRect.bottom - qrMaxSide - gap).coerceAtLeast(colRect.top + 3f)
            barcodeSlot = LabelRect(colRect.left, colRect.top, colRect.right, barBottom)
            val availQrH = (colRect.bottom - (barcodeSlot.bottom + gap)).coerceAtLeast(1f)
            val qrSide = min(colRect.width, availQrH)
            val qrLeft = colRect.centerX - qrSide / 2f
            val qrTop = colRect.bottom - qrSide
            qrSlot = LabelRect(qrLeft, qrTop, qrLeft + qrSide, qrTop + qrSide)
        } else {
            // Sequential edge-first slicing:
            //   1. LEFT & RIGHT side strips
            //   2. TOP & BOTTOM horizontal bands
            //   3. CENTER bands (choosing the larger remaining half for body text)
            // This guarantees CENTER never splits the space before an edge element is placed.
            val bothVertical = wantBarcode && wantQr &&
                effectiveBarcodeSide in listOf(LabelElementPosition.TOP, LabelElementPosition.BOTTOM, LabelElementPosition.CENTER) &&
                qrPos in listOf(LabelElementPosition.TOP, LabelElementPosition.BOTTOM, LabelElementPosition.CENTER)

            fun sliceQr(pos: LabelElementPosition) {
                val availH = work.height
                val availW = work.width
                val maxVertRatio = if (bothVertical) 0.34f else 0.50f
                when (pos) {
                    LabelElementPosition.LEFT -> {
                        val s = min(availH, availW * 0.36f).coerceAtLeast(1f)
                        val rTop = work.top + (availH - s) / 2f
                        qrSlot = LabelRect(work.left, rTop, work.left + s, rTop + s)
                        work = LabelRect((qrSlot!!.right + gap).coerceAtMost(work.right), work.top, work.right, work.bottom)
                    }
                    LabelElementPosition.RIGHT -> {
                        val s = min(availH, availW * 0.36f).coerceAtLeast(1f)
                        val rTop = work.top + (availH - s) / 2f
                        qrSlot = LabelRect(work.right - s, rTop, work.right, rTop + s)
                        work = LabelRect(work.left, work.top, (qrSlot!!.left - gap).coerceAtLeast(work.left), work.bottom)
                    }
                    LabelElementPosition.TOP -> {
                        val s = min(availW * 0.40f, availH * maxVertRatio).coerceAtLeast(1f)
                        qrSlot = LabelRect(work.centerX - s / 2f, work.top, work.centerX + s / 2f, work.top + s)
                        work = LabelRect(work.left, (qrSlot!!.bottom + gap).coerceAtMost(work.bottom), work.right, work.bottom)
                    }
                    LabelElementPosition.BOTTOM -> {
                        val s = min(availW * 0.40f, availH * maxVertRatio).coerceAtLeast(1f)
                        qrSlot = LabelRect(work.centerX - s / 2f, work.bottom - s, work.centerX + s / 2f, work.bottom)
                        work = LabelRect(work.left, work.top, work.right, (qrSlot!!.top - gap).coerceAtLeast(work.top))
                    }
                    LabelElementPosition.CENTER -> {
                        val s = min(availW * 0.40f, availH * 0.46f).coerceAtLeast(1f)
                        val rTop = work.top + (availH - s) * 0.52f
                        qrSlot = LabelRect(work.centerX - s / 2f, rTop, work.centerX + s / 2f, rTop + s)
                        val above = (qrSlot!!.top - gap) - work.top
                        val below = work.bottom - (qrSlot!!.bottom + gap)
                        work = if (above >= below) {
                            LabelRect(work.left, work.top, work.right, (qrSlot!!.top - gap).coerceAtLeast(work.top))
                        } else {
                            LabelRect(work.left, (qrSlot!!.bottom + gap).coerceAtMost(work.bottom), work.right, work.bottom)
                        }
                    }
                }
            }

            fun sliceBarcode(pos: LabelElementPosition) {
                val availH = work.height
                val availW = work.width
                val vertRatio = if (bothVertical) 0.36f else 0.44f
                when (pos) {
                    LabelElementPosition.LEFT -> {
                        val bw = (availW * 0.44f).coerceIn(min(6f, availW * 0.5f), availW * 0.6f)
                        barcodeSlot = LabelRect(work.left, work.top, work.left + bw, work.bottom)
                        work = LabelRect((barcodeSlot!!.right + gap).coerceAtMost(work.right), work.top, work.right, work.bottom)
                    }
                    LabelElementPosition.RIGHT -> {
                        val bw = (availW * 0.44f).coerceIn(min(6f, availW * 0.5f), availW * 0.6f)
                        barcodeSlot = LabelRect(work.right - bw, work.top, work.right, work.bottom)
                        work = LabelRect(work.left, work.top, (barcodeSlot!!.left - gap).coerceAtLeast(work.left), work.bottom)
                    }
                    LabelElementPosition.TOP -> {
                        val bh = (availH * vertRatio).coerceAtMost(availH * 0.56f).coerceAtLeast(1f)
                        barcodeSlot = LabelRect(work.left, work.top, work.right, work.top + bh)
                        work = LabelRect(work.left, (barcodeSlot!!.bottom + gap).coerceAtMost(work.bottom), work.right, work.bottom)
                    }
                    LabelElementPosition.BOTTOM -> {
                        val bh = (availH * vertRatio).coerceAtMost(availH * 0.56f).coerceAtLeast(1f)
                        barcodeSlot = LabelRect(work.left, work.bottom - bh, work.right, work.bottom)
                        work = LabelRect(work.left, work.top, work.right, (barcodeSlot!!.top - gap).coerceAtLeast(work.top))
                    }
                    LabelElementPosition.CENTER -> {
                        val bh = (availH * vertRatio).coerceAtMost(availH * 0.52f).coerceAtLeast(1f)
                        val bTop = work.top + (availH - bh) * 0.52f
                        barcodeSlot = LabelRect(work.left, bTop, work.right, bTop + bh)
                        val above = (barcodeSlot!!.top - gap) - work.top
                        val below = work.bottom - (barcodeSlot!!.bottom + gap)
                        work = if (above >= below) {
                            LabelRect(work.left, work.top, work.right, (barcodeSlot!!.top - gap).coerceAtLeast(work.top))
                        } else {
                            LabelRect(work.left, (barcodeSlot!!.bottom + gap).coerceAtMost(work.bottom), work.right, work.bottom)
                        }
                    }
                }
            }

            fun priority(pos: LabelElementPosition): Int = when (pos) {
                LabelElementPosition.LEFT, LabelElementPosition.RIGHT -> 0
                LabelElementPosition.TOP, LabelElementPosition.BOTTOM -> 1
                LabelElementPosition.CENTER -> 2
            }

            val tasks = buildList {
                if (wantQr) add(priority(qrPos) to { sliceQr(qrPos) })
                if (wantBarcode && effectiveBarcodeSide != null) {
                    add(priority(effectiveBarcodeSide) to { sliceBarcode(effectiveBarcodeSide) })
                }
            }.sortedBy { it.first }

            tasks.forEach { it.second.invoke() }
        }

        // Preserve barcode graphic aspect ratio inside barcodeSlot (reserve strip below for human-readable text)
        val barcodeImageRect = barcodeSlot?.let { slot ->
            val labelTextH = (h * 0.082f).coerceIn(1.7f, 3.0f).coerceAtMost(slot.height * 0.34f)
            val padMm = min(margins.innerPadding * 0.5f, 0.8f)
            val maxImgW = max(1f, slot.width - padMm * 2f)
            val maxImgH = max(1f, slot.height - labelTextH - padMm * 1.5f)
            val imgH = min(maxImgH, maxImgW / 2.2f).coerceAtLeast(min(1.8f, maxImgH))
            val imgW = min(maxImgW, max(imgH * 4.6f, maxImgW * 0.88f))
            val imgLeft = slot.centerX - imgW / 2f
            val imgTop = slot.top + padMm * 0.6f
            LabelRect(imgLeft, imgTop, imgLeft + imgW, imgTop + imgH)
        }

        val bodyRect = LabelRect(
            left = work.left,
            top = work.top,
            right = max(work.left, work.right),
            bottom = max(work.top, work.bottom)
        )

        return LabelLayoutSpec(
            totalWidthMm = w,
            totalHeightMm = h,
            marginsMm = margins,
            contentRect = contentRect,
            headerRect = headerRect,
            bodyRect = bodyRect,
            barcodeRect = barcodeSlot,
            barcodeImageRect = barcodeImageRect,
            qrRect = qrSlot,
            footerRect = footerRect,
            codeMode = codeMode,
            footerAlign = footerAlign,
            hasHeaderBand = preset.hasHeaderBand,
            hasFooterBand = preset.hasFooterBand
        )
    }
}
