package com.example.alarmapp

import android.widget.Button
import android.widget.TextView
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.infowindow.InfoWindow

class MemoInfoWindow(
    layoutResId: Int,
    mapView: MapView,
    private val memo: LocationMemo,
    private val onEditClick: (LocationMemo) -> Unit,
    private val onDeleteClick: (LocationMemo) -> Unit
) : InfoWindow(layoutResId, mapView) {

    override fun onOpen(item: Any?) {
        val tvTime = mView.findViewById<TextView>(R.id.tv_memo_time)
        val tvText = mView.findViewById<TextView>(R.id.tv_memo_text)
        val btnEdit = mView.findViewById<Button>(R.id.btn_edit_memo)
        val btnDelete = mView.findViewById<Button>(R.id.btn_delete_memo)

        tvTime.text = memo.time
        tvText.text = memo.memo

        btnEdit.setOnClickListener {
            onEditClick(memo)
            close()
        }

        btnDelete.setOnClickListener {
            onDeleteClick(memo)
            close()
        }
        
        mView.setOnClickListener {
            close()
        }
    }

    override fun onClose() {
        // Nothing special to do here
    }
}
