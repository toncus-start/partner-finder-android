package com.partnerfinder.app.adapters;

import android.content.ClipData;
import android.content.res.ColorStateList;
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
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.imageview.ShapeableImageView;

import com.partnerfinder.app.R;
import com.partnerfinder.app.models.Partner;
import com.partnerfinder.app.utils.FormatUtils;
import com.partnerfinder.app.utils.PhotoLoader;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Partner cards plus a pagination footer.
 *
 * The footer (item_footer) shows a spinner while the next page loads and
 * "End of results · N total" once the directory is exhausted, so users can
 * always tell whether more results exist (the previous build had no such
 * signal).
 */
public class PartnerAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    public interface OnLoadMoreListener {
        void onLoadMore();
    }

    public interface OnFavouriteToggleListener {
        void onFavouriteChanged(int privateNo, boolean wasFavourite, boolean nowFavourite);
    }

    private static final int TYPE_PARTNER = 0;
    private static final int TYPE_FOOTER = 1;

    /** Gender ring drawn around a real photo, in dp. */
    private static final float AVATAR_RING_DP = 2f;

    private final List<Partner> partners = new ArrayList<>();
    private final List<Boolean> expanded = new ArrayList<>();
    private final Set<Integer> favouriteIds = new HashSet<>();

    private OnLoadMoreListener loadMoreListener;
    private OnFavouriteToggleListener favouriteListener;
    private boolean removeOnUnfavourite = false;
    private String highlightQuery = "";
    private boolean highlightEmail = false;

    private boolean loadingMore = false;
    private boolean endReached = false;
    private int totalCount = 0;
    private boolean footerEnabled = true;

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

    /**
     * Favourites are a complete, non-paginated list, so the footer is hidden
     * there; the search list keeps it to explain pagination state.
     */
    public void setFooterEnabled(boolean enabled) {
        if (footerEnabled == enabled) return;
        footerEnabled = enabled;
        notifyDataSetChanged();
    }

    /** GridLayoutManager helper: the footer always spans the full row. */
    public int getSpanSize(int position, int spanCount) {
        return position < partners.size() ? 1 : spanCount;
    }

    /** Drives the footer: loading spinner, "end of results" or nothing yet. */
    public void setFooterState(boolean loading, boolean end, int total) {
        boolean changed = loadingMore != loading || endReached != end || totalCount != total;
        loadingMore = loading;
        endReached = end;
        totalCount = total;
        if (changed && !partners.isEmpty()) {
            notifyItemChanged(partners.size());
        }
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

    @Override
    public int getItemViewType(int position) {
        return position < partners.size() ? TYPE_PARTNER : TYPE_FOOTER;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        if (viewType == TYPE_FOOTER) {
            return new FooterViewHolder(inflater.inflate(R.layout.item_footer, parent, false));
        }
        return new PartnerViewHolder(inflater.inflate(R.layout.item_partner, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        if (holder instanceof PartnerViewHolder) {
            ((PartnerViewHolder) holder).bind(
                    partners.get(position), expanded.get(position), highlightQuery, highlightEmail);

            if (position == partners.size() - 1 && loadMoreListener != null) {
                loadMoreListener.onLoadMore();
            }
        } else if (holder instanceof FooterViewHolder) {
            ((FooterViewHolder) holder).bind(loadingMore, endReached, totalCount);
        }
    }

    @Override
    public int getItemCount() {
        return partners.size() + (partners.isEmpty() || !footerEnabled ? 0 : 1);
    }

    // ════════════════════════════ FOOTER ════════════════════════════

    static class FooterViewHolder extends RecyclerView.ViewHolder {

        private final ProgressBar progressBar;
        private final TextView label;

        FooterViewHolder(@NonNull View itemView) {
            super(itemView);
            progressBar = itemView.findViewById(R.id.pbFooter);
            label = itemView.findViewById(R.id.tvFooter);
        }

        void bind(boolean loading, boolean end, int total) {
            progressBar.setVisibility(loading ? View.VISIBLE : View.GONE);
            if (loading) {
                label.setVisibility(View.VISIBLE);
                label.setText(R.string.loading_more);
            } else if (end && total > 0) {
                label.setVisibility(View.VISIBLE);
                label.setText(itemView.getContext().getString(R.string.end_of_results, total));
            } else {
                label.setVisibility(View.GONE);
            }
        }
    }

    // ════════════════════════════ CARD ════════════════════════════

    class PartnerViewHolder extends RecyclerView.ViewHolder {

        private final TextView tvName, tvPrivateNo, tvLocation, tvEmail, tvNextBilling, tvUid,
                tvGender, tvAgeRow, tvInterests, tvAliases;
        private final ImageView btnFavourite, btnExpand, btnCopyEmail, ivAvatar;
        private final ShapeableImageView ivPhoto;
        private final TextView tvAvatarInitial;
        private final View btnCopy, rowAge, rowInterests, rowEmail, rowLocation, rowBilling,
                rowUid, rowGender, rowAliases, avatarContainer;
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
            tvAgeRow         = itemView.findViewById(R.id.tvAgeRow);
            tvInterests      = itemView.findViewById(R.id.tvInterests);
            tvAliases        = itemView.findViewById(R.id.tvAliases);
            btnFavourite     = itemView.findViewById(R.id.btnFavourite);
            btnExpand        = itemView.findViewById(R.id.btnExpand);
            btnCopyEmail     = itemView.findViewById(R.id.btnCopyEmail);
            btnCopy          = itemView.findViewById(R.id.btnCopy);
            rowAge           = itemView.findViewById(R.id.rowAge);
            rowInterests     = itemView.findViewById(R.id.rowInterests);
            rowEmail         = itemView.findViewById(R.id.rowEmail);
            rowLocation      = itemView.findViewById(R.id.rowLocation);
            rowBilling       = itemView.findViewById(R.id.rowBilling);
            rowUid           = itemView.findViewById(R.id.rowUid);
            rowGender        = itemView.findViewById(R.id.rowGender);
            rowAliases       = itemView.findViewById(R.id.rowAliases);
            avatarContainer  = itemView.findViewById(R.id.avatarContainer);
            ivAvatar         = itemView.findViewById(R.id.ivAvatar);
            ivPhoto          = itemView.findViewById(R.id.ivPhoto);
            tvAvatarInitial  = itemView.findViewById(R.id.tvAvatarInitial);
            headerInfo       = itemView.findViewById(R.id.headerInfo);
            detailsContainer = itemView.findViewById(R.id.detailsContainer);
        }

        void bind(Partner partner, boolean isExpanded, String query, boolean emailHighlight) {
            Context context = itemView.getContext();

            tvName.setText(emailHighlight ? partner.getName() : highlight(partner.getName(), query));

            // Previous names (backend search_names index, from the nightly
            // OpenTalk sync). Name searches match these, so a partner stays
            // findable after a rename.
            List<String> aliases = FormatUtils.aliasesOf(
                    partner.getSearchNames(), partner.getName());
            String matchingAlias = FormatUtils.firstMatchingAlias(aliases, query);
            boolean matchedViaAlias = matchingAlias != null
                    && !FormatUtils.matchesQuery(partner.getName(), query);

            // "Private No: 7849 · 32 yrs" — age inline, plus the previous name
            // that matched the current search so the row explains itself.
            String privateNo = context.getString(R.string.private_no_label, partner.getPrivateNo());
            String age = FormatUtils.ageLabel(partner.getAge());
            StringBuilder meta = new StringBuilder(privateNo);
            if (!age.isEmpty()) meta.append(" · ").append(age);
            if (matchedViaAlias) {
                meta.append(" · ").append(
                        context.getString(R.string.was_known_as, matchingAlias));
            }
            tvPrivateNo.setText(meta.toString());

            // Full alias list in the expanded details.
            if (aliases.isEmpty()) {
                rowAliases.setVisibility(View.GONE);
            } else {
                rowAliases.setVisibility(View.VISIBLE);
                String joined = TextUtils.join(", ", aliases);
                tvAliases.setText(highlight(
                        context.getString(R.string.aliases_label, joined), query));
            }

            bindRow(rowLocation, tvLocation,
                    buildLocation(partner.getCountry(), partner.getState()));

            String email = TextUtils.isEmpty(partner.getEmail()) ? null : partner.getEmail();
            bindOptional(tvEmail, email, emailHighlight ? query : null);
            rowEmail.setVisibility(email == null ? View.GONE : View.VISIBLE);
            if (email != null) {
                View.OnClickListener copyEmail = v -> copyToClipboard(
                        context, "Email", email, context.getString(R.string.copied_email));
                rowEmail.setOnClickListener(copyEmail);
                btnCopyEmail.setOnClickListener(copyEmail);
            }

            bindRow(rowAge, tvAgeRow,
                    age.isEmpty() ? null : context.getString(R.string.age_label, partner.getAge()));

            String interests = FormatUtils.splitInterests(partner.getInterests()).isEmpty()
                    ? null
                    : context.getString(R.string.interests_label, formatInterests(partner.getInterests()));
            bindRow(rowInterests, tvInterests, interests);

            String billing = formatNextBilling(partner.getNextBillingDate());
            bindRow(rowBilling, tvNextBilling,
                    billing == null
                            ? null
                            : context.getString(R.string.next_billing_label, billing));

            bindRow(rowUid, tvUid,
                    TextUtils.isEmpty(partner.getUid())
                            ? null
                            : context.getString(R.string.uid_label, partner.getUid()));

            // Gender: avatar tint for instant scanning + spelled out in details.
            boolean male = "Male".equalsIgnoreCase(partner.getGender());
            boolean female = "Female".equalsIgnoreCase(partner.getGender());
            int accentRes = male ? R.color.gender_male
                    : female ? R.color.gender_female
                    : R.color.gender_unknown;
            int containerRes = male ? R.color.gender_male_container
                    : female ? R.color.gender_female_container
                    : R.color.gender_unknown_container;
            int accent = ContextCompat.getColor(context, accentRes);

            ViewCompat.setBackgroundTintList(avatarContainer, ColorStateList.valueOf(
                    ContextCompat.getColor(context, containerRes)));
            ivAvatar.setImageTintList(ColorStateList.valueOf(accent));
            tvAvatarInitial.setTextColor(accent);

            // Avatar, in order of preference:
            //   1. the real photo the backend stored from OpenTalk (photoUrl),
            //   2. the partner's initial in the gender-accent colour,
            //   3. the generic person icon.
            // The photo is loaded on top of the two fallbacks, so it simply
            // covers them once it arrives — and a recycled row can never keep
            // the previous partner's face (PhotoLoader tags each request).
            String initial = FormatUtils.initialsOf(partner.getName());
            if (initial.isEmpty()) {
                tvAvatarInitial.setVisibility(View.GONE);
                ivAvatar.setVisibility(View.VISIBLE);
            } else {
                tvAvatarInitial.setText(initial);
                tvAvatarInitial.setVisibility(View.VISIBLE);
                ivAvatar.setVisibility(View.GONE);
            }

            String photoUrl = FormatUtils.photoUrlOf(partner.getPhotoUrl());
            if (photoUrl == null) {
                PhotoLoader.get(context).clear(ivPhoto);
            } else {
                // A 2dp gender-coloured ring keeps gender readable with a photo.
                ivPhoto.setStrokeColor(ColorStateList.valueOf(accent));
                ivPhoto.setStrokeWidth(AVATAR_RING_DP
                        * context.getResources().getDisplayMetrics().density);
                PhotoLoader.get(context).load(photoUrl, ivPhoto);
            }

            String genderText = TextUtils.isEmpty(partner.getGender())
                    ? context.getString(R.string.gender_unspecified)
                    : partner.getGender();
            bindRow(rowGender, tvGender, context.getString(R.string.gender_label, genderText));
            tvGender.setTextColor(accent);

            boolean fav = favouriteIds.contains(partner.getPrivateNo());
            btnFavourite.setImageResource(fav ? R.drawable.ic_star_filled : R.drawable.ic_star_outline);
            btnFavourite.setContentDescription(context.getString(
                    fav ? R.string.cd_remove_favourite : R.string.cd_add_favourite));
            btnFavourite.setOnClickListener(v -> onFavouriteClicked());

            detailsContainer.setVisibility(isExpanded ? View.VISIBLE : View.GONE);
            btnExpand.setImageResource(isExpanded ? R.drawable.ic_expand_less : R.drawable.ic_expand_more);
            btnExpand.setContentDescription(context.getString(
                    isExpanded ? R.string.cd_collapse : R.string.cd_expand));

            View.OnClickListener toggle = v -> {
                int pos = getAdapterPosition();
                if (pos == RecyclerView.NO_POSITION || pos >= partners.size()) return;
                boolean now = !expanded.get(pos);
                expanded.set(pos, now);
                notifyItemChanged(pos);
            };
            headerInfo.setOnClickListener(toggle);
            btnExpand.setOnClickListener(toggle);

            View.OnClickListener copyPrivateNo = v -> copyToClipboard(
                    context,
                    "Private No",
                    String.valueOf(partner.getPrivateNo()),
                    context.getString(R.string.copied, partner.getPrivateNo()));
            btnCopy.setOnClickListener(copyPrivateNo);
            // Power-user shortcut: long-press anywhere on the card copies it.
            itemView.setOnLongClickListener(v -> {
                copyPrivateNo.onClick(v);
                return true;
            });
        }

        private void copyToClipboard(Context context, String label, String value, String toast) {
            ClipboardManager cm = (ClipboardManager) context
                    .getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText(label, value));
            }
            Toast.makeText(context, toast, Toast.LENGTH_SHORT).show();
        }

        private void onFavouriteClicked() {
            int pos = getAdapterPosition();
            if (pos == RecyclerView.NO_POSITION || pos >= partners.size()) return;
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

        /** Binds a detail row, hiding the whole row (icon included) when empty. */
        private void bindRow(View row, TextView tv, String text) {
            if (TextUtils.isEmpty(text)) {
                row.setVisibility(View.GONE);
            } else {
                row.setVisibility(View.VISIBLE);
                tv.setText(text);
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

        private static String formatInterests(String raw) {
            List<String> tags = FormatUtils.splitInterests(raw);
            StringBuilder sb = new StringBuilder();
            for (String tag : tags) {
                if (sb.length() > 0) sb.append(", ");
                // Capitalise the first letter so tags read as labels.
                sb.append(Character.toUpperCase(tag.charAt(0)))
                        .append(tag.length() > 1 ? tag.substring(1) : "");
            }
            return sb.toString();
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
            String formatted = FormatUtils.formatDate(iso);
            if (formatted != null) return formatted;
            int t = iso.indexOf('T');
            return t > 0 ? iso.substring(0, t) : iso;
        }
    }
}
