package com.albaqarah.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.util.LruCache;
import android.view.ViewGroup;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.io.InputStream;

/** Shows one Mushaf page image per swipe position. Position 0 is page 2. */
public class PageAdapter extends RecyclerView.Adapter<PageAdapter.Holder> {

    /** Turns black text into soft light-grey text for night mode. */
    private static final ColorMatrixColorFilter NIGHT_FILTER = new ColorMatrixColorFilter(new ColorMatrix(new float[]{
            -0.9f, 0, 0, 0, 235,
            0, -0.9f, 0, 0, 235,
            0, 0, -0.9f, 0, 225,
            0, 0, 0, 1, 0
    }));

    private final Context context;
    private final LruCache<Integer, Bitmap> cache = new LruCache<>(5);
    private boolean night;

    public PageAdapter(Context context, boolean night) {
        this.context = context.getApplicationContext();
        this.night = night;
    }

    public void setNight(boolean night) {
        this.night = night;
        notifyDataSetChanged();
    }

    @Override
    public int getItemCount() {
        return PageData.PAGE_COUNT;
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ImageView iv = new ImageView(parent.getContext());
        iv.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setAdjustViewBounds(false);
        int pad = Math.round(10 * parent.getResources().getDisplayMetrics().density);
        iv.setPadding(pad, pad, pad, pad);
        return new Holder(iv);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        int page = position + PageData.FIRST_PAGE;
        holder.image.setImageBitmap(load(page));
        holder.image.setColorFilter(night ? NIGHT_FILTER : null);
        holder.image.setContentDescription(PageData.title(page));
    }

    private Bitmap load(int page) {
        Bitmap b = cache.get(page);
        if (b != null) return b;
        try (InputStream in = context.getAssets().open(PageData.imageAsset(page))) {
            b = BitmapFactory.decodeStream(in);
            if (b != null) cache.put(page, b);
        } catch (Exception e) {
            b = null;
        }
        return b;
    }

    static class Holder extends RecyclerView.ViewHolder {
        final ImageView image;

        Holder(ImageView v) {
            super(v);
            image = v;
        }
    }
}
