package com.safin.screenzoom.overlay

import android.content.Context
import android.util.AttributeSet
import android.view.LayoutInflater
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.TextView
import com.safin.screenzoom.R

class ZoomControlBarView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : FrameLayout(context, attrs, defStyleAttr) {

    interface Listener {
        fun onZoomOutClick()
        fun onZoomInClick()
        fun onResetClick()
    }

    var listener: Listener? = null

    private val btnZoomOut: ImageButton
    private val tvZoomLevel: TextView
    private val btnZoomIn: ImageButton
    private val btnZoomReset: ImageButton

    init {
        LayoutInflater.from(context).inflate(R.layout.overlay_zoom_control_bar, this, true)
        btnZoomOut = findViewById(R.id.btn_zoom_out)
        tvZoomLevel = findViewById(R.id.tv_zoom_level)
        btnZoomIn = findViewById(R.id.btn_zoom_in)
        btnZoomReset = findViewById(R.id.btn_zoom_reset)

        btnZoomOut.setOnClickListener { listener?.onZoomOutClick() }
        btnZoomIn.setOnClickListener { listener?.onZoomInClick() }
        btnZoomReset.setOnClickListener { listener?.onResetClick() }
    }

    fun renderState(scaleLabel: String, canZoomOut: Boolean, canZoomIn: Boolean) {
        tvZoomLevel.text = scaleLabel
        btnZoomOut.isEnabled = canZoomOut
        btnZoomOut.alpha = if (canZoomOut) ENABLED_ALPHA else DISABLED_ALPHA
        btnZoomIn.isEnabled = canZoomIn
        btnZoomIn.alpha = if (canZoomIn) ENABLED_ALPHA else DISABLED_ALPHA
    }

    companion object {
        private const val ENABLED_ALPHA = 1.0f
        private const val DISABLED_ALPHA = 0.35f
    }
}
