package com.pacosotelo.coro.tools;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.RelativeLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.cardview.widget.CardView;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.pacosotelo.coro.R;
import com.pacosotelo.coro.modelos.Canto;
import com.pacosotelo.coro.modelos.Esquema;
import com.pacosotelo.coro.ui.CantoActivity;
import com.pacosotelo.coro.ui.ModificarEsquemaActivity;
import com.pacosotelo.coro.ui.NuevoEsquemaActivity;
import com.pacosotelo.coro.viewmodel.CantosViewModel;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public class AdaptadorEsquemas extends RecyclerView.Adapter<AdaptadorEsquemas.ViewHolder> {
    private final LayoutInflater mInflater;
    private final Context contexto;
    private List<Esquema> listaEsquemas;
    private Map<String, Canto> mapaCantosGlobales; // Búsqueda O(1)
    private final RecyclerView.RecycledViewPool viewPool = new RecyclerView.RecycledViewPool();

    public AdaptadorEsquemas(List<Esquema> listaEsquemas, Context contexto, CantosViewModel cantosViewModel) {
        this.mInflater = LayoutInflater.from(contexto);
        this.contexto = contexto;
        this.listaEsquemas = new ArrayList<>(listaEsquemas);
        this.mapaCantosGlobales = new HashMap<>();
    }

    public void actualizarCantosGlobales(List<Canto> cantos) {
        this.mapaCantosGlobales.clear();
        if (cantos != null) {
            for (Canto c : cantos) {
                if (c != null && c.getId() != null) {
                    this.mapaCantosGlobales.put(c.getId(), c);
                }
            }
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = mInflater.inflate(R.layout.item_esquema, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        holder.bindData(listaEsquemas.get(position));
    }

    @Override
    public int getItemCount() {
        return listaEsquemas.size();
    }

    public void setLista(List<Esquema> listaEsquemas) {
        actualizarLista(listaEsquemas);
    }

    public void actualizarLista(List<Esquema> nuevaLista) {
        DiffUtil.DiffResult diffResult = DiffUtil.calculateDiff(new DiffUtil.Callback() {
            @Override
            public int getOldListSize() {
                return listaEsquemas.size();
            }

            @Override
            public int getNewListSize() {
                return nuevaLista.size();
            }

            @Override
            public boolean areItemsTheSame(int oldItemPosition, int newItemPosition) {
                try {
                    Esquema oldE = listaEsquemas.get(oldItemPosition);
                    Esquema newE = nuevaLista.get(newItemPosition);
                    if (oldE == null || newE == null || oldE.getId() == null || newE.getId() == null) {
                        return false;
                    }
                    return oldE.getId().equals(newE.getId());
                } catch (Exception e) {
                    return false;
                }
            }

            @Override
            public boolean areContentsTheSame(int oldItemPosition, int newItemPosition) {
                try {
                    Esquema oldE = listaEsquemas.get(oldItemPosition);
                    Esquema newE = nuevaLista.get(newItemPosition);

                    if (oldE == null || newE == null) return false;

                    boolean nombreIgual = Objects.equals(oldE.getNombre(), newE.getNombre());
                    boolean cantosIgual = Objects.equals(oldE.getCantosIds(), newE.getCantosIds());

                    return nombreIgual && cantosIgual;
                } catch (Exception e) {
                    return false;
                }
            }
        });

        this.listaEsquemas.clear();
        this.listaEsquemas.addAll(nuevaLista);
        diffResult.dispatchUpdatesTo(this);
    }

    public class ViewHolder extends RecyclerView.ViewHolder {
        TextView nombreEsquema;
        ImageButton btnDuplicarEsquema;
        RecyclerView listaCantosEsquema;
        CardView cvEsquema;
        RelativeLayout rlEsquema;

        @SuppressLint("ClickableViewAccessibility")
        ViewHolder(View itemView) {
            super(itemView);

            nombreEsquema = itemView.findViewById(R.id.tvNombreEsquema);
            btnDuplicarEsquema = itemView.findViewById(R.id.btnDuplicarEsquema);
            listaCantosEsquema = itemView.findViewById(R.id.lvCantosEsquema);
            listaCantosEsquema.setLayoutManager(new LinearLayoutManager(contexto));
            listaCantosEsquema.setRecycledViewPool(viewPool);
            cvEsquema = itemView.findViewById(R.id.cvEsquema);
            rlEsquema = itemView.findViewById(R.id.itemEsquema);

            listaCantosEsquema.setOnTouchListener((v, event) -> {
                v.getParent().requestDisallowInterceptTouchEvent(true);
                return false;
            });

            cvEsquema.setOnClickListener(view -> {
                int pos = getAbsoluteAdapterPosition();
                if (listaEsquemas == null || pos < 0 || pos >= listaEsquemas.size()) return;
                Esquema esquema = listaEsquemas.get(pos);

                // Asegurar que el esquema que se pasa tenga los cantos completos,
                // resolviéndolos primero si es que Firebase solo mandó los cantosIds
                esquema.setCantos(resolverCantos(esquema));

                Intent i = new Intent(contexto, ModificarEsquemaActivity.class);
                i.putExtra("esquema", esquema);
                contexto.startActivity(i);
                if (contexto instanceof Activity) {
                    Transiciones.left((Activity) contexto);
                }
            });

            if (btnDuplicarEsquema != null) {
                btnDuplicarEsquema.setOnClickListener(v -> {
                    int pos = getAbsoluteAdapterPosition();
                    if (listaEsquemas == null || pos < 0 || pos >= listaEsquemas.size()) return;
                    Esquema esquema = listaEsquemas.get(pos);
                    if (esquema == null) return;

                    ArrayList<Canto> cantosResueltos = resolverCantos(esquema);
                    String nombreCopia = (esquema.getNombre() != null && !esquema.getNombre().trim().isEmpty())
                            ? esquema.getNombre().trim() + " (Copia)"
                            : "";

                    Intent i = new Intent(contexto, NuevoEsquemaActivity.class);
                    i.putExtra("esDuplicado", true);
                    i.putExtra("nombreInicial", nombreCopia);
                    i.putExtra("listaCantosInicial", cantosResueltos);
                    contexto.startActivity(i);
                    if (contexto instanceof Activity) {
                        Transiciones.left((Activity) contexto);
                    }
                });
            }
        }

        private void bindData(final Esquema esquema) {
            if (esquema == null) return;
            nombreEsquema.setText(esquema.getNombre() != null ? esquema.getNombre() : "");

            List<Canto> cantos = resolverCantos(esquema);

            CantoItemAdapter adapter = new CantoItemAdapter(cantos, (canto, i) -> {
                int pos = getAbsoluteAdapterPosition();
                if (listaEsquemas == null || pos < 0 || pos >= listaEsquemas.size()) return;

                Esquema esq = listaEsquemas.get(pos);
                Intent intent = new Intent(contexto, CantoActivity.class);
                intent.putExtra("canto", canto);
                intent.putExtra("esquema", esq);
                intent.putExtra("listaCantos", new ArrayList<>(cantos)); // Pasamos la lista resuelta directamente
                intent.putExtra("bandera", true);
                intent.putExtra("indice", i);

                contexto.startActivity(intent);
                if (contexto instanceof Activity) {
                    Transiciones.left((Activity) contexto);
                }
            });
            listaCantosEsquema.setAdapter(adapter);
        }

    }

    private ArrayList<Canto> resolverCantos(Esquema esquema) {
        ArrayList<Canto> cantos = new ArrayList<>();
        if (esquema == null) return cantos;
        if (esquema.getCantosIds() != null && mapaCantosGlobales != null) {
            for (String cantoId : esquema.getCantosIds()) {
                Canto c = mapaCantosGlobales.get(cantoId);
                if (c != null) {
                    cantos.add(c);
                }
            }
        }
        if (cantos.isEmpty() && esquema.getCantos() != null) {
            cantos.addAll(esquema.getCantos());
        }
        return cantos;
    }
}
