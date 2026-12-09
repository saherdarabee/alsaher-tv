package com.alsaher.tv.ui

import android.view.ViewGroup
import android.widget.ImageView
import androidx.core.content.ContextCompat
import androidx.leanback.widget.ImageCardView
import androidx.leanback.widget.Presenter
import com.alsaher.tv.R
import com.alsaher.tv.data.Kind
import com.alsaher.tv.data.MediaItem
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy

/** يرسم بطاقة لكل عنصر: بوستر للأفلام والمسلسلات، شعار للقنوات، أيقونة للإعدادات. */
class CardPresenter : Presenter() {

    override fun onCreateViewHolder(parent: ViewGroup): Presenter.ViewHolder {
        val card = ImageCardView(parent.context)
        card.isFocusable = true
        card.isFocusableInTouchMode = true
        card.setInfoAreaBackgroundColor(ContextCompat.getColor(parent.context, R.color.card_bg))
        return Presenter.ViewHolder(card)
    }

    override fun onBindViewHolder(viewHolder: Presenter.ViewHolder, item: Any?) {
        val media = item as? MediaItem ?: return
        val card = viewHolder.view as ImageCardView
        val ctx = card.context
        val density = ctx.resources.displayMetrics.density

        val (w, h) = when (media.kind) {
            Kind.CHANNEL -> 240 to 135
            Kind.ACTION -> 200 to 140
            else -> 170 to 250
        }
        card.setMainImageDimensions((w * density).toInt(), (h * density).toInt())
        card.titleText = media.title
        card.contentText = when (media.kind) {
            Kind.MOVIE -> media.year ?: ctx.getString(R.string.kind_movie)
            Kind.SERIES -> media.year ?: ctx.getString(R.string.kind_series)
            Kind.CHANNEL -> ctx.getString(R.string.kind_channel)
            Kind.ACTION -> ""
        }

        if (media.kind == Kind.ACTION) {
            card.setMainImageScaleType(ImageView.ScaleType.CENTER_INSIDE)
            card.mainImage = if (media.iconRes != 0) ContextCompat.getDrawable(ctx, media.iconRes) else null
            return
        }

        card.setMainImageScaleType(
            if (media.kind == Kind.CHANNEL) ImageView.ScaleType.FIT_CENTER else ImageView.ScaleType.CENTER_CROP
        )
        val imageView = card.mainImageView ?: return
        if (media.poster.isNullOrBlank()) {
            card.mainImage = ContextCompat.getDrawable(ctx, R.drawable.card_placeholder)
            return
        }
        Glide.with(ctx.applicationContext)
            .load(media.poster)
            .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
            .placeholder(R.drawable.card_placeholder)
            .error(R.drawable.card_placeholder)
            .into(imageView)
    }

    override fun onUnbindViewHolder(viewHolder: Presenter.ViewHolder) {
        val card = viewHolder.view as ImageCardView
        card.mainImageView?.let { Glide.with(card.context.applicationContext).clear(it) }
        card.badgeImage = null
        card.mainImage = null
    }
}
