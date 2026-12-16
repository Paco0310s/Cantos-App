package com.pacosotelo.coro.tools;

import android.os.Handler;
import android.os.Looper;

import com.pacosotelo.coro.modelos.Canto;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class CantosPublicosClient {

    public static final String ENDPOINT_BUSCAR = "https://api.cantos.pacosotelo.com/cantos/publicos";
    public static final String ENDPOINT_FILTROS = "https://api.cantos.pacosotelo.com/cantos/publicos/filtros";
    public static final int DEFAULT_LIMIT = 150;

    private static final ExecutorService HTTP_EXECUTOR = Executors.newFixedThreadPool(2);
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

    private CantosPublicosClient() {
    }

    public static final class FiltroOpcion {
        public final String valor;
        public final int conteo;

        public FiltroOpcion(String valor, int conteo) {
            this.valor = valor;
            this.conteo = conteo;
        }
    }

    public static final class FiltrosResult {
        public final int totalCantos;
        public final List<FiltroOpcion> momentos;
        public final List<FiltroOpcion> tiempos;

        public FiltrosResult(int totalCantos, List<FiltroOpcion> momentos, List<FiltroOpcion> tiempos) {
            this.totalCantos = totalCantos;
            this.momentos = momentos;
            this.tiempos = tiempos;
        }
    }

    public static final class BusquedaResult {
        public final int total;
        public final List<Canto> items;

        public BusquedaResult(int total, List<Canto> items) {
            this.total = total;
            this.items = items;
        }
    }

    public interface Callback<T> {
        void onSuccess(T result);
        void onError(String message);
    }

    public static void obtenerFiltros(Callback<FiltrosResult> callback) {
        HTTP_EXECUTOR.execute(() -> {
            try {
                String body = getJson(ENDPOINT_FILTROS);
                JSONObject json = new JSONObject(body);
                int totalCantos = json.optInt("totalCantos", 0);
                List<FiltroOpcion> momentos = parseFiltros(json.optJSONArray("momentos"));
                List<FiltroOpcion> tiempos = parseFiltros(json.optJSONArray("tiempos"));
                FiltrosResult result = new FiltrosResult(totalCantos, momentos, tiempos);
                MAIN_HANDLER.post(() -> callback.onSuccess(result));
            } catch (Exception e) {
                String msg = e.getMessage() != null ? e.getMessage() : "Error al cargar filtros";
                MAIN_HANDLER.post(() -> callback.onError(msg));
            }
        });
    }

    public static void buscar(String q, String momento, String tiempo, Callback<BusquedaResult> callback) {
        HTTP_EXECUTOR.execute(() -> {
            try {
                StringBuilder urlBuilder = new StringBuilder(ENDPOINT_BUSCAR);
                urlBuilder.append("?limit=").append(DEFAULT_LIMIT);

                if (q != null && !q.trim().isEmpty()) {
                    urlBuilder.append("&q=").append(URLEncoder.encode(q.trim(), "UTF-8"));
                }
                if (momento != null && !momento.trim().isEmpty()) {
                    urlBuilder.append("&momento=").append(URLEncoder.encode(momento.trim(), "UTF-8"));
                }
                if (tiempo != null && !tiempo.trim().isEmpty()) {
                    urlBuilder.append("&tiempo=").append(URLEncoder.encode(tiempo.trim(), "UTF-8"));
                }

                String body = getJson(urlBuilder.toString());
                JSONObject json = new JSONObject(body);
                int total = json.optInt("total", 0);
                JSONArray itemsArr = json.optJSONArray("items");
                List<Canto> items = parseCantos(itemsArr);
                BusquedaResult result = new BusquedaResult(total, items);
                MAIN_HANDLER.post(() -> callback.onSuccess(result));
            } catch (Exception e) {
                String msg = e.getMessage() != null ? e.getMessage() : "Error al consultar cantos públicos";
                MAIN_HANDLER.post(() -> callback.onError(msg));
            }
        });
    }

    private static String getJson(String urlString) throws Exception {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(urlString);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(15000);
            conn.setRequestProperty("Accept", "application/json");

            int status = conn.getResponseCode();
            if (status >= 200 && status < 300) {
                return readStream(conn.getInputStream());
            }

            String errBody = readStream(conn.getErrorStream());
            throw new IllegalStateException("HTTP " + status + (errBody.isEmpty() ? "" : ": " + errBody));
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private static String readStream(InputStream stream) {
        if (stream == null) return "";
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line);
            }
        } catch (Exception ignored) {
        }
        return sb.toString();
    }

    private static List<FiltroOpcion> parseFiltros(JSONArray arr) {
        List<FiltroOpcion> list = new ArrayList<>();
        if (arr == null) return list;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject obj = arr.optJSONObject(i);
            if (obj == null) continue;
            String valor = obj.optString("valor", "").trim();
            int conteo = obj.optInt("conteo", 0);
            if (!valor.isEmpty()) {
                list.add(new FiltroOpcion(valor, conteo));
            }
        }
        return list;
    }

    private static List<Canto> parseCantos(JSONArray arr) {
        List<Canto> list = new ArrayList<>();
        if (arr == null) return list;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject obj = arr.optJSONObject(i);
            if (obj == null) continue;

            Canto c = new Canto();
            c.setId(obj.optString("id", ""));
            c.setNombre(obj.optString("nombre", ""));
            c.setLetra(obj.optString("letra", ""));
            c.setAutor(obj.optString("autor", ""));
            c.setTono(obj.optString("tono", ""));
            c.setGrupo_id(obj.optString("grupo_id", ""));
            c.setApp(obj.optString("app", ""));
            c.setFecha_creacion(obj.optString("fecha_creacion", ""));
            c.setFecha_modificacion(obj.optString("fecha_modificacion", ""));
            c.setCreado_por(obj.optString("creado_por", ""));
            c.setModificado_por(obj.optString("modificado_por", ""));
            c.setPublico(obj.optBoolean("publico", true));
            c.setVisible(obj.optBoolean("visible", true));
            c.setMomentos(parseStringList(obj.optJSONArray("momentos")));
            c.setTiempos(parseStringList(obj.optJSONArray("tiempos")));

            if (!c.getId().isEmpty() && !c.getNombre().isEmpty()) {
                list.add(c);
            }
        }
        return list;
    }

    private static ArrayList<String> parseStringList(JSONArray arr) {
        ArrayList<String> result = new ArrayList<>();
        if (arr == null) return result;
        for (int i = 0; i < arr.length(); i++) {
            String val = arr.optString(i, "").trim();
            if (!val.isEmpty()) {
                result.add(val);
            }
        }
        return result;
    }
}
