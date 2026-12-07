package org.muzzzlo.player.core.library

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream
import javax.inject.Inject

/**
 * Cuts a cover out of the picture embedded in a file: decoded with a power-of-two sample size to save memory on big
 * pictures, reduced to a longer side of at most [MAX_SIDE] for lists or [LARGE_SIDE] for the big player, and encoded
 * as JPEG. Call off the main thread.
 */
internal class CoverThumbnailer
    @Inject
    constructor() {
        /** JPEG bytes of [picture] reduced to [maxSide], or null when it is not an image Android can decode. */
        fun thumbnail(
            picture: ByteArray,
            maxSide: Int = MAX_SIDE,
        ): ByteArray? {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(picture, 0, picture.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            val options =
                BitmapFactory.Options().apply {
                    inSampleSize = sampleSizeFor(bounds.outWidth, bounds.outHeight, maxSide)
                }
            val decoded = BitmapFactory.decodeByteArray(picture, 0, picture.size, options) ?: return null
            val (width, height) = scaledSize(decoded.width, decoded.height, maxSide)
            val reduced =
                if (width == decoded.width) decoded else Bitmap.createScaledBitmap(decoded, width, height, true)
            val out = ByteArrayOutputStream()
            check(reduced.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)) { "Cannot encode the cover" }
            return out.toByteArray()
        }

        companion object {
            /** Covers in lists, cards and the mini player, at most 112 dp on screen. */
            const val MAX_SIDE = 512

            /**
             * The cover of the big player, 284 dp and more (about 800 px on dense screens): 512 px stretched that far
             * shows steps on sharp edges (task 2.7.17).
             */
            const val LARGE_SIDE = 1024
            const val JPEG_QUALITY = 85
        }
    }
