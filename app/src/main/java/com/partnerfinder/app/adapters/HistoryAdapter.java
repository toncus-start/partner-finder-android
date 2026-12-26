package com.partnerfinder.app.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.partnerfinder.app.R;
import com.partnerfinder.app.models.SearchHistory;
import com.partnerfinder.app.utils.FormatUtils;
import com.partnerfinder.app.utils.SearchModes;

import java.util.ArrayList;
import java.util.List;

/**
 * Search-history rows. Meta line reads
 * "contains · 4 result(s) · 2 hr ago" so users can see when a search ran.
 */
public class HistoryAdapter extends RecyclerView.Adapter<HistoryAdapter.HistoryViewHolder> {

    public interface OnItemClickListener {
        void onItemClick(SearchHistory history);
    }

    public interface OnDeleteClickListener {
        void onDelete(SearchHistory history, int position);
    }

    private final List<SearchHistory> history = new ArrayList<>();
    private final OnItemClickListener listener;
    private OnDeleteClickListener deleteListener;

    public HistoryAdapter(OnItemClickListener listener) {
        this.listener = listener;
    }

    public void setOnDeleteClickListener(OnDeleteClickListener listener) {
        this.deleteListener = listener;
    }

    public void setHistory(List<SearchHistory> newHistory) {
        history.clear();
        if (newHistory != null) {
            history.addAll(newHistory);
        }
        notifyDataSetChanged();
    }

    public void removeAt(int position, boolean notify) {
        if (position < 0 || position >= history.size()) return;
        history.remove(position);
        if (notify) notifyItemRemoved(position);
    }

    public void restoreAt(int position, SearchHistory item) {
        int safe = Math.max(0, Math.min(position, history.size()));
        history.add(safe, item);
        notifyItemInserted(safe);
    }

    public SearchHistory getItem(int position) {
        return history.get(position);
    }

    @NonNull
    @Override
    public HistoryViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_history, parent, false);
        return new HistoryViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull HistoryViewHolder holder, int position) {
        SearchHistory item = history.get(position);
        holder.tvQuery.setText(item.getQuery());
        holder.tvMeta.setText(buildMeta(holder, item));
        holder.itemView.setOnClickListener(v -> {
            if (listener != null) listener.onItemClick(item);
        });
        holder.btnDelete.setOnClickListener(v -> {
            if (deleteListener == null) return;
            int pos = holder.getBindingAdapterPosition();
            if (pos != RecyclerView.NO_POSITION) deleteListener.onDelete(history.get(pos), pos);
        });
    }

    private static String buildMeta(HistoryViewHolder holder, SearchHistory item) {
        String meta = holder.itemView.getContext().getString(
                R.string.history_meta,
                SearchModes.labelOf(item.getMode()),
                item.getResultCount());
        String time = FormatUtils.relativeTime(holder.itemView.getContext(), item.getSearchedAt());
        return time.isEmpty() ? meta : meta + " · " + time;
    }

    @Override
    public int getItemCount() {
        return history.size();
    }

    static class HistoryViewHolder extends RecyclerView.ViewHolder {
        TextView tvQuery;
        TextView tvMeta;
        ImageView btnDelete;

        HistoryViewHolder(@NonNull View itemView) {
            super(itemView);
            tvQuery = itemView.findViewById(R.id.tvQuery);
            tvMeta  = itemView.findViewById(R.id.tvMeta);
            btnDelete = itemView.findViewById(R.id.btnDelete);
        }
    }
}
