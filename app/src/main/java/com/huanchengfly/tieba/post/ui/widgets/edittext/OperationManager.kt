package com.huanchengfly.tieba.post.ui.widgets.edittext

import android.os.Bundle
import android.os.Parcelable
import android.text.Editable
import android.text.TextWatcher
import android.widget.EditText
import kotlinx.parcelize.Parcelize
import java.util.ArrayDeque

class OperationManager(private val editText: EditText) : TextWatcher {
    private val undoOpts = ArrayDeque<EditOperation>()
    private val redoOpts = ArrayDeque<EditOperation>()
    private var opt: EditOperation? = null
    private var enable = true

    fun disable(): OperationManager {
        enable = false
        return this
    }

    fun enable(): OperationManager {
        enable = true
        return this
    }

    override fun beforeTextChanged(s: CharSequence, start: Int, count: Int, after: Int) {
        if (count > 0 && enable) {
            val end = start + count
            val current = opt ?: EditOperation().also { opt = it }
            current.src = s.subSequence(start, end).toString()
            current.srcStart = start
            current.srcEnd = end
        }
    }

    override fun onTextChanged(s: CharSequence, start: Int, before: Int, count: Int) {
        if (count > 0 && enable) {
            val end = start + count
            val current = opt ?: EditOperation().also { opt = it }
            current.dst = s.subSequence(start, end).toString()
            current.dstStart = start
            current.dstEnd = end
        }
    }

    override fun afterTextChanged(s: Editable) {
        if (enable && opt != null) {
            redoOpts.clear()
            undoOpts.push(opt!!)
        }
        opt = null
    }

    fun canUndo(): Boolean = undoOpts.isNotEmpty()

    fun canRedo(): Boolean = redoOpts.isNotEmpty()

    fun undo(): Boolean {
        if (!canUndo()) return false
        val undoOpt = undoOpts.pop()
        disable()
        undoOpt.undo(editText)
        enable()
        redoOpts.push(undoOpt)
        return true
    }

    fun redo(): Boolean {
        if (!canRedo()) return false
        val redoOpt = redoOpts.pop()
        disable()
        redoOpt.redo(editText)
        enable()
        undoOpts.push(redoOpt)
        return true
    }

    fun exportState(): Bundle = Bundle().apply {
        putParcelableArrayList(KEY_UNDO_OPTS, ArrayList(undoOpts))
        putParcelableArrayList(KEY_REDO_OPTS, ArrayList(redoOpts))
    }

    @Suppress("DEPRECATION")
    fun importState(state: Bundle?) {
        if (state == null) return
        val savedUndo = state.getParcelableArrayList<EditOperation>(KEY_UNDO_OPTS).orEmpty()
        undoOpts.clear()
        undoOpts.addAll(savedUndo)
        val savedRedo = state.getParcelableArrayList<EditOperation>(KEY_REDO_OPTS).orEmpty()
        redoOpts.clear()
        redoOpts.addAll(savedRedo)
    }

    @Parcelize
    private data class EditOperation(
        var src: String? = null,
        var srcStart: Int = 0,
        var srcEnd: Int = 0,
        var dst: String? = null,
        var dstStart: Int = 0,
        var dstEnd: Int = 0,
    ) : Parcelable {
        fun undo(text: EditText) {
            val editable = text.text
            var idx = -1
            if (dstEnd > 0) {
                editable.delete(dstStart, dstEnd)
                if (src == null) idx = dstStart
            }
            val s = src
            if (s != null) {
                editable.insert(srcStart, s)
                idx = srcStart + s.length
            }
            if (idx >= 0) text.setSelection(idx.coerceAtMost(editable.length))
        }

        fun redo(text: EditText) {
            val editable = text.text
            var idx = -1
            if (srcEnd > 0) {
                editable.delete(srcStart, srcEnd)
                if (dst == null) idx = srcStart
            }
            val d = dst
            if (d != null) {
                editable.insert(dstStart, d)
                idx = dstStart + d.length
            }
            if (idx >= 0) text.setSelection(idx.coerceAtMost(editable.length))
        }
    }

    companion object {
        private const val KEY_UNDO_OPTS = "KEY_UNDO_OPTS"
        private const val KEY_REDO_OPTS = "KEY_REDO_OPTS"
    }
}
