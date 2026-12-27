package com.snowtrack.app.social

import android.graphics.Bitmap
import android.net.Uri
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.snowtrack.app.SnowTrackApp
import com.snowtrack.app.data.db.FriendEntity
import com.snowtrack.app.model.FriendSeed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class AddOutcome { ADDED, UPDATED, SELF, INVALID }

data class AddResult(val outcome: AddOutcome, val nickname: String = "")

/** A QR-kód tartalma: snowtrack://friend?id=<UUID>&n=<becenév> */
object FriendLink {

    fun build(uuid: String, nickname: String): String =
        "snowtrack://friend?id=${Uri.encode(uuid)}&n=${Uri.encode(nickname)}"

    fun parse(raw: String): FriendSeed? {
        val uri = try {
            Uri.parse(raw.trim())
        } catch (e: Exception) {
            return null
        }
        if (uri.scheme != "snowtrack" || uri.host != "friend") return null
        val id = uri.getQueryParameter("id") ?: return null
        if (id.length < 8) return null
        val nick = uri.getQueryParameter("n").orEmpty().ifBlank { "Barát" }.take(24)
        return FriendSeed(id, nick)
    }

    /** Egyszeri beolvasás után a barát örökre a Room adatbázisban marad. */
    suspend fun addFriend(app: SnowTrackApp, raw: String): AddResult = withContext(Dispatchers.IO) {
        val seed = parse(raw) ?: return@withContext AddResult(AddOutcome.INVALID)
        if (seed.uuid == app.prefs.uuid) return@withContext AddResult(AddOutcome.SELF, seed.nickname)
        val dao = app.db.friendDao()
        val existing = dao.getById(seed.uuid)
        if (existing == null) {
            dao.upsert(FriendEntity(uuid = seed.uuid, nickname = seed.nickname, addedAt = System.currentTimeMillis()))
            app.friendSync.syncNow()
            AddResult(AddOutcome.ADDED, seed.nickname)
        } else {
            dao.update(existing.copy(nickname = seed.nickname))
            AddResult(AddOutcome.UPDATED, seed.nickname)
        }
    }

    fun qrBitmap(content: String, sizePx: Int = 768): Bitmap {
        val hints = mapOf(
            EncodeHintType.MARGIN to 1,
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.CHARACTER_SET to "UTF-8"
        )
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val pixels = IntArray(sizePx * sizePx)
        for (y in 0 until sizePx) {
            val offset = y * sizePx
            for (x in 0 until sizePx) {
                pixels[offset + x] = if (matrix[x, y]) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
            }
        }
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        bmp.setPixels(pixels, 0, sizePx, 0, 0, sizePx, sizePx)
        return bmp
    }
}
