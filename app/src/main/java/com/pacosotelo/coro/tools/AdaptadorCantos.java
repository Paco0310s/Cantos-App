package com.pacosotelo.coro.tools;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.appcompat.widget.PopupMenu;
import androidx.cardview.widget.CardView;
import androidx.core.app.ActivityCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.RecyclerView;
import com.pacosotelo.coro.R;
import com.pacosotelo.coro.modelos.Canto;
import com.pacosotelo.coro.ui.CantoActivity;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class AdaptadorCantos extends RecyclerView.Adapter<AdaptadorCantos.ViewHolder> {
    private final LayoutInflater mInflater;
    private final Context contexto;
    private List<Canto> listaCantos;

    public AdaptadorCantos(List<Canto> listaCantos, Context contexto) {
        this.mInflater = LayoutInflater.from(contexto);
        this.contexto = contexto;
        this.listaCantos = new ArrayList<>(listaCantos);
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = mInflater.inflate(R.layout.item_canto, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        holder.bindData(listaCantos.get(position));
    }

    @Override
    public int getItemCount() {
        return listaCantos.size();
    }

    public void setLista(List<Canto> listaCantos) {
        actualizarLista(listaCantos);
    }

    public void actualizarLista(List<Canto> nuevaLista) {
        List<Canto> safeLista = (nuevaLista != null) ? nuevaLista : new ArrayList<>();
        if (safeLista == this.listaCantos) {
            safeLista = new ArrayList<>(safeLista);
        }
        final List<Canto> finalNuevaLista = safeLista;

        DiffUtil.DiffResult diffResult = DiffUtil.calculateDiff(new DiffUtil.Callback() {
            @Override
            public int getOldListSize() {
                return listaCantos.size();
            }

            @Override
            public int getNewListSize() {
                return finalNuevaLista.size();
            }

            @Override
            public boolean areItemsTheSame(int oldItemPosition, int newItemPosition) {
                Canto oldC = listaCantos.get(oldItemPosition);
                Canto newC = finalNuevaLista.get(newItemPosition);
                if (oldC == null || newC == null || oldC.getId() == null || newC.getId() == null) {
                    return false;
                }
                return oldC.getId().equals(newC.getId());
            }

            @Override
            public boolean areContentsTheSame(int oldItemPosition, int newItemPosition) {
                Canto oldC = listaCantos.get(oldItemPosition);
                Canto newC = finalNuevaLista.get(newItemPosition);
                if (oldC == null || newC == null) {
                    return false;
                }
                return Objects.equals(oldC.getNombre(), newC.getNombre())
                        && Objects.equals(oldC.getMomentos(), newC.getMomentos())
                        && Objects.equals(oldC.getTiempos(), newC.getTiempos())
                        && Objects.equals(oldC.getTono(), newC.getTono())
                        && Objects.equals(oldC.getAutor(), newC.getAutor());
            }
        });

        this.listaCantos.clear();
        this.listaCantos.addAll(finalNuevaLista);
        diffResult.dispatchUpdatesTo(this);
    }

    public class ViewHolder extends RecyclerView.ViewHolder {
        TextView nombreCanto, momentoCanto, tiempoCanto;
        //ImageButton bOpciones;
        CardView cv;

        @SuppressLint("NonConstantResourceId")
        ViewHolder(View itemView) {
            super(itemView);

            nombreCanto = itemView.findViewById(R.id.tNombreCanto);
            momentoCanto = itemView.findViewById(R.id.tMomentoCanto);
            tiempoCanto = itemView.findViewById(R.id.tTiempoCanto);
            //bOpciones = itemView.findViewById(R.id.bOpciones);
            cv = itemView.findViewById(R.id.cvCanto);

            itemView.setOnClickListener(v -> {
                int pos = getAbsoluteAdapterPosition();
                if (pos == RecyclerView.NO_POSITION || pos < 0 || pos >= listaCantos.size()) {
                    return;
                }
                Canto canto = listaCantos.get(pos);
                if (canto == null) {
                    return;
                }

                Intent i = new Intent(contexto, CantoActivity.class);
                i.putExtra("canto", canto);

                contexto.startActivity(i);
                if (contexto instanceof Activity) {
                    Transiciones.left((Activity) contexto);
                }
            });

            /*bOpciones.setOnClickListener(v -> {
                final PopupMenu popupMenu = new PopupMenu(contexto, bOpciones);
                popupMenu.getMenuInflater().inflate(R.menu.popup_menu_canto,popupMenu.getMenu());
                popupMenu.setOnMenuItemClickListener(menuItem -> {
                    switch (menuItem.getItemId()) {
                        case R.id.pdf:
                            return true;
                        default:
                            return false;
                    }
                });
                popupMenu.show();
            });*/
        }

        private void bindData(final Canto canto) {
            if (canto == null) return;
            nombreCanto.setText(canto.getNombre() != null ? canto.getNombre() : "");
            momentoCanto.setText(canto.getMomentos() != null ? canto.getMomentos().toString() : "[]");
            tiempoCanto.setText(canto.getTiempos() != null ? canto.getTiempos().toString() : "[]");
        }

    }
}
