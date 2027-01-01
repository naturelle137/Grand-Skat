// SPDX-License-Identifier: EUPL-1.2
package io.github.naturelle137.grandskat.engine

/** The functions of `engine/src/android.rs`. Use [Engine] instead. */
internal object NativeEngine {
    init {
        System.loadLibrary("grand_skat_engine")
    }

    @JvmStatic external fun load(model: ByteArray, sha256: String): Boolean
    @JvmStatic external fun create(config: String, seed: Long): Long
    @JvmStatic external fun restore(save: String): Long
    @JvmStatic external fun release(session: Long)
    @JvmStatic external fun save(session: Long): String?
    @JvmStatic external fun view(session: Long): String?
    @JvmStatic external fun records(session: Long): String?
    @JvmStatic external fun act(session: Long, action: String): String?
    @JvmStatic external fun nextDeal(session: Long): Boolean
    @JvmStatic external fun decide(session: Long): String?
    @JvmStatic external fun answer(session: Long): String?
    @JvmStatic external fun work(session: Long, ahead: Int): String?
    @JvmStatic external fun prepare(work: String)
    @JvmStatic external fun stop()
}
