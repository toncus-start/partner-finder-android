package com.partnerfinder.app.adapters;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Typeface;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.TextUtils;
import android.text.style.StyleSpan;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.partnerfinder.app.R;
import com.partnerfinder.app.models.Partner;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class PartnerAdapter extends RecyclerView.Adapter<PartnerAdapter.PartnerViewHolder> {

    public interface OnLoadMoreListener {
        void onLoadMore();
    }

    public interface OnFavouriteToggleListener {
        void onFavouriteChanged(int privateNo, boolean wasFavourite, boolean nowFavourite);
    }

    private final List<Partner> partners = new ArrayList<>();
    private final List<Boolean> expanded = new ArrayList<>();
    private final Set<Integer> favouriteIds = new HashSet<>();

    private OnLoadMoreListener loadMoreListener;
    private OnFavouriteToggleListener favouriteListener;
    private boolean removeOnUnfavourite = false;
    private String highlightQuery = "";
    private boolean highlightEmail = false;

    public void setOnLoadMoreListener(OnLoadMoreListener listener) {
        this.loadMoreListener = listener;
    }

    public void setOnFavouriteToggleListener(OnFavouriteToggleListener listener) {
        this.favouriteListener = listener;
    }

    public void setRemoveOnUnfavourite(boolean remove) {
        this.removeOnUnfavourite = remove;
    }

    public void setFavouriteIds(Set<Integer> ids) {
        favouriteIds.clear();
        if (ids != null) favouriteIds.addAll(ids);
        notifyDataSetChanged();
    }

    public void setHighlight(String query, boolean email) {
        this.highlightQuery = query == null ? "" : query.trim();
        this.highlightEmail = email;
    }

    public void setPartners(List<Partner> newPartners) {
        partners.clear();
        expanded.clear();
        if (newPartners != null) {
            partners.addAll(newPartners);
            for (int i = 0; i < newPartners.size(); i++) {
                expanded.add(false);
            }
        }
        notifyDataSetChanged();
    }

    public void appendPartners(List<Partner> more) {
        if (more == null || more.isEmpty()) return;
        int start = partners.size();
        partners.addAll(more);
        for (int i = 0; i < more.size(); i++) {
            expanded.add(false);
        }
        notifyItemRangeInserted(start, more.size());
    }

    public void revertFavourite(int privateNo, boolean wasFavourite) {
        if (wasFavourite) {
            favouriteIds.add(privateNo);
        } else {
            favouriteIds.remove(privateNo);
        }
        for (int i = 0; i < partners.size(); i++) {
            if (partners.get(i).getPrivateNo() == privateNo) {
                notifyItemChanged(i);
                return;
            }
        }
    }

    @NonNull
    @Override
    public PartnerViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_partner, parent, false);
        return new PartnerViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull PartnerViewHolder holder, int position) {
        holder.bind(partners.get(position), expanded.get(position), highlightQuery, highlightEmail);

        if (position == partners.size() - 1 && loadMoreListener != null) {
            loadMoreListener.onLoadMore();
        }
    }

    @Override
    public int getItemCount() {
        return partners.size();
    }

    class PartnerViewHolder extends RecyclerView.ViewHolder {

        private final TextView tvName, tvPrivateNo, tvLocation, tvEmail, tvNextBilling, tvUid, tvGender;
        private final ImageView btnFavourite, btnCopy, btnExpand;
        private final LinearLayout headerInfo, detailsContainer;

        PartnerViewHolder(@NonNull View itemView) {
            super(itemView);
            tvName           = itemView.findViewById(R.id.tvName);
            tvPrivateNo      = itemView.findViewById(R.id.tvPrivateNo);
            tvLocation       = itemView.findViewById(R.id.tvLocation);
            tvEmail          = itemView.findViewById(R.id.tvEmail);
            tvNextBilling    = itemView.findViewById(R.id.tvNextBilling);
            tvUid            = itemView.findViewById(R.id.tvUid);
            tvGender         = itemView.findViewById(R.id.tvGender);
            btnFavourite     = itemView.findViewById(R.id.btnFavourite);
            btnCopy          = itemView.findViewById(R.id.btnCopy);
            btnExpand        = itemView.findViewById(R.id.btnExpand);
            headerInfo       = itemView.findViewById(R.id.headerInfo);
            detailsContainer = itemView.findViewById(R.id.detailsContainer);
        }

        void bind(Partner partner, boolean isExpanded, String query, boolean emailHighlight) {
            tvName.setText(emailHighlight ? partner.getName() : highlight(partner.getName(), query));

            tvPrivateNo.setText(itemView.getContext()
                    .getString(R.string.private_no_label, partner.getPrivateNo()));

            bindOptional(tvLocation, buildLocation(partner.getCountry(), partner.getState()), null);

            bindOptional(tvEmail,
                    TextUtils.isEmpty(partner.getEmail()) ? null : partner.getEmail(),
                    emailHighlight ? query : null);

            String billing = formatNextBilling(partner.getNextBillingDate());
            bindOptional(tvNextBilling,
                    billing == null
                            ? null
                            : itemView.getContext().getString(R.string.next_billing_label, billing),
                    null);

            bindOptional(tvUid,
                    TextUtils.isEmpty(partner.getUid())
                            ? null
                            : itemView.getContext().getString(R.string.uid_label, partner.getUid()),
                    null);

            tvGender.setText(partner.getGender());
            int colorRes;
            if ("Male".equalsIgnoreCase(partner.getGender())) {
                colorRes = R.color.gender_male;
            } else if ("Female".equalsIgnoreCase(partner.getGender())) {
                colorRes = R.color.gender_female;
            } else {
                colorRes = R.color.gender_unknown;
            }
            tvGender.setTextColor(ContextCompat.getColor(itemView.getContext(), colorRes));

            boolean fav = favouriteIds.contains(partner.getPrivateNo());
            btnFavourite.setImageResource(fav ? R.drawable.ic_star_filled : R.drawable.ic_star_outline);
            btnFavourite.setOnClickListener(v -> onFavouriteClicked());

            detailsContainer.setVisibility(isExpanded ? View.VISIBLE : View.GONE);
            btnExpand.setImageResource(isExpanded ? R.drawable.ic_expand_less : R.drawable.ic_expand_more);

            View.OnClickListener toggle = v -> {
                int pos = getAdapterPosition();
                if (pos == RecyclerView.NO_POSITION) return;
                boolean now = !expanded.get(pos);
                expanded.set(pos, now);
                notifyItemChanged(pos);
            };
            headerInfo.setOnClickListener(toggle);
            btnExpand.setOnClickListener(toggle);

            btnCopy.setOnClickListener(v -> {
                ClipboardManager cm = (ClipboardManager) itemView.getContext()
                        .getSystemService(Context.CLIPBOARD_SERVICE);
                cm.setPrimaryClip(ClipData.newPlainText(
                        "Private No", String.valueOf(partner.getPrivateNo())));
                Toast.makeText(itemView.getContext(),
                        itemView.getContext().getString(R.string.copied, partner.getPrivateNo()),
                        Toast.LENGTH_SHORT).show();
            });
        }

        private void onFavouriteClicked() {
            int pos = getAdapterPosition();
            if (pos == RecyclerView.NO_POSITION) return;
            Partner p = partners.get(pos);
            boolean wasFav = favouriteIds.contains(p.getPrivateNo());
            boolean nowFav = !wasFav;

            if (nowFav) {
                favouriteIds.add(p.getPrivateNo());
            } else {
                favouriteIds.remove(p.getPrivateNo());
            }

            if (removeOnUnfavourite && !nowFav) {
                partners.remove(pos);
                expanded.remove(pos);
                notifyItemRemoved(pos);
            } else {
                notifyItemChanged(pos);
            }

            if (favouriteListener != null) {
                favouriteListener.onFavouriteChanged(p.getPrivateNo(), wasFav, nowFav);
            }
        }

        private void bindOptional(TextView tv, String text, String highlightTerm) {
            if (TextUtils.isEmpty(text)) {
                tv.setVisibility(View.GONE);
            } else {
                tv.setVisibility(View.VISIBLE);
                tv.setText(highlightTerm != null && !highlightTerm.isEmpty()
                        ? highlight(text, highlightTerm)
                        : text);
            }
        }

        private static CharSequence highlight(String text, String query) {
            if (TextUtils.isEmpty(text) || TextUtils.isEmpty(query)) return text;
            int idx = text.toLowerCase(Locale.ROOT).indexOf(query.toLowerCase(Locale.ROOT));
            if (idx < 0) return text;
            SpannableString span = new SpannableString(text);
            span.setSpan(new StyleSpan(Typeface.BOLD), idx, idx + query.length(),
                    Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            return span;
        }

        private static String buildLocation(String country, String state) {
            if (TextUtils.isEmpty(country) && TextUtils.isEmpty(state)) return null;
            if (TextUtils.isEmpty(country)) return state;
            if (TextUtils.isEmpty(state)) return country;
            return country + ", " + state;
        }

        private static String formatNextBilling(String iso) {
            if (TextUtils.isEmpty(iso)) return null;
            int t = iso.indexOf('T');
            return t > 0 ? iso.substring(0, t) : iso;
        }
    }
}