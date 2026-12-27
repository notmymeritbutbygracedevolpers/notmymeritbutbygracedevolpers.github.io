package app.printnest.render

import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.util.Matrix

/**
 * Turns places on a page as it is seen, [width] wide and [height] high, into places on the page as it is stored. Both count
 * from the lower left corner. Many scanners store a page as it lay on the glass and only note how it has to be turned.
 */
internal fun PDPage.seen(width: Float, height: Float): Matrix {
    val b = cropBox
    val sideways = rotation % 180 != 0
    val fx = (if (sideways) b.height else b.width) / width
    val fy = (if (sideways) b.width else b.height) / height
    return when (rotation.mod(360)) {
        90 -> Matrix(0f, fx, -fy, 0f, b.lowerLeftX + b.width, b.lowerLeftY)
        180 -> Matrix(-fx, 0f, 0f, -fy, b.lowerLeftX + b.width, b.lowerLeftY + b.height)
        270 -> Matrix(0f, -fx, fy, 0f, b.lowerLeftX, b.lowerLeftY + b.height)
        else -> Matrix(fx, 0f, 0f, fy, b.lowerLeftX, b.lowerLeftY)
    }
}
