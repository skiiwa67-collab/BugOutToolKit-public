package com.skiiwa.bugout

import android.content.Context
import android.graphics.*
import androidx.core.content.ContextCompat

/** Da Vinci v3 art: VectorDrawable category icons on palette-colored pins; photo-frame avatars for family. */
object Icons {
    private fun bmp(sz: Int, f: (Canvas, Paint) -> Unit): Bitmap =
        Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888).also { val c = Canvas(it); f(c, Paint(Paint.ANTI_ALIAS_FLAG)) }
    /** Map pin: palette color disc + 2dp white outline (dark map) with the category icon in its ink color. */
    fun category(ctx: Context, cat: String, sz: Int = 64): Bitmap = pal(ctx, Palette.of(cat), sz)
    fun pal(ctx: Context, p: Pal, sz: Int = 64): Bitmap = bmp(sz) { c, paint ->
        paint.style = Paint.Style.FILL; paint.color = Color.WHITE; c.drawCircle(sz / 2f, sz / 2f, sz / 2f - 1, paint)
        paint.color = Color.parseColor(p.base); c.drawCircle(sz / 2f, sz / 2f, sz / 2f - 5, paint)
        ContextCompat.getDrawable(ctx, p.icon)!!.mutate().apply {
            setTint(Color.parseColor(p.ink)); val m = (sz * 0.22f).toInt(); setBounds(m, m, sz - m, sz - m); draw(c) }
    }
    fun avatar(ctx: Context, m: FamilyMember, cant: Boolean): Bitmap {
        val base = when { m.isDog -> "dog"; m.role == FamilyRole.CHILD -> "kid"; else -> "adult" }
        val id = ctx.resources.getIdentifier("avatar_${base}" + (if (cant) "_cant" else ""), "drawable", ctx.packageName)
        return BitmapFactory.decodeResource(ctx.resources, id)
    }
    fun avatarKey(m: FamilyMember, cant: Boolean) = "avatar-" + (when { m.isDog -> "dog"; m.role == FamilyRole.CHILD -> "kid"; else -> "adult" }) + (if (cant) "-cant" else "")
}
