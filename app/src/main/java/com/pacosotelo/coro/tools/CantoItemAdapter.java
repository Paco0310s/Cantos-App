package com.pacosotelo.coro.tools;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.pacosotelo.coro.R;
import com.pacosotelo.coro.modelos.Canto;

import java.util.List;

public class CantoItemAdapter extends RecyclerView.Adapter<CantoItemAdapter.ViewHolder> {

    public interface OnCantoClickListener {
        void onCantoClick(Canto canto, int position);
    }

    private final List<Canto> cantos;
    private final OnCantoClickListener listener;

    public CantoItemAdapter(List<Canto> cantos, OnCantoClickListener listener) {
        this.cantos = cantos;
        this.listener = listener;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_canto_esquema, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Canto canto = cantos.get(position);
        holder.textView.setText(canto != null && canto.getNombre() != null ? canto.getNombre() : "");
        holder.itemView.setOnClickListener(v -> {
            int pos = holder.getBindingAdapterPosition();
            if (pos != RecyclerView.NO_POSITION && pos >= 0 && pos < cantos.size() && listener != null) {
                listener.onCantoClick(cantos.get(pos), pos);
            }
        });
    }

    @Override
    public int getItemCount() {
        return cantos != null ? cantos.size() : 0;
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        TextView textView;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            textView = itemView.findViewById(R.id.textView);
        }
    }
}
