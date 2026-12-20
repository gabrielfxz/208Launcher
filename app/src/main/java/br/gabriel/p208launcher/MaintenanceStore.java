package br.gabriel.p208launcher;

import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Lembretes de manutenção por quilometragem (óleo, filtros, correia/velas, freios)
 * e utilitário de backup/restauração JSON de todas as preferências do launcher.
 */
final class MaintenanceStore {

    static class Item {
        final String key;
        final String name;
        final int intervalKm;
        int nextKm;

        Item(String key, String name, int intervalKm, int nextKm) {
            this.key = key;
            this.name = name;
            this.intervalKm = intervalKm;
            this.nextKm = nextKm;
        }
    }

    static double currentOdometerKm(SharedPreferences prefs) {
        return prefs.getFloat("odometer_km", 0f);
    }

    static void setOdometerKm(SharedPreferences prefs, double km) {
        prefs.edit().putFloat("odometer_km", (float) Math.max(0, km)).apply();
    }

    static void addOdometerKm(SharedPreferences prefs, double deltaKm) {
        if (deltaKm <= 0) return;
        double cur = currentOdometerKm(prefs);
        if (cur > 0) setOdometerKm(prefs, cur + deltaKm);
    }

    static List<Item> loadItems(SharedPreferences prefs) {
        List<Item> list = new ArrayList<Item>();
        list.add(new Item("maint_oil", "Óleo + filtro (EC5)", 10000, prefs.getInt("maint_oil", 0)));
        list.add(new Item("maint_air", "Filtros ar / cabine / comb.", 15000, prefs.getInt("maint_air", 0)));
        list.add(new Item("maint_belt", "Correia dentada / velas", 50000, prefs.getInt("maint_belt", 0)));
        list.add(new Item("maint_brakes", "Revisão freios / fluido", 30000, prefs.getInt("maint_brakes", 0)));
        return list;
    }

    static void markDone(SharedPreferences prefs, Item item) {
        int cur = (int) Math.round(currentOdometerKm(prefs));
        int next = cur > 0 ? cur + item.intervalKm : item.intervalKm;
        prefs.edit().putInt(item.key, next).apply();
    }

    static void setNextKm(SharedPreferences prefs, String key, int nextKm) {
        prefs.edit().putInt(key, Math.max(0, nextKm)).apply();
    }

    /** Retorna texto curto de alerta se algum item estiver vencido ou a <= 500 km, senão null. */
    static String urgentAlert(SharedPreferences prefs) {
        double odo = currentOdometerKm(prefs);
        if (odo <= 0) return null;
        for (Item it : loadItems(prefs)) {
            if (it.nextKm <= 0) continue;
            double rem = it.nextKm - odo;
            if (rem <= 0) return "REVISÃO VENCIDA";
            if (rem <= 500) return "REVISÃO EM " + Math.round(rem) + " km";
        }
        return null;
    }

    static String summaryText(SharedPreferences prefs) {
        double odo = currentOdometerKm(prefs);
        Locale pt = Locale.forLanguageTag("pt-BR");
        StringBuilder sb = new StringBuilder();
        sb.append("Hodômetro atual: ")
                .append(odo > 0 ? String.format(pt, "%.0f km", odo) : "não configurado")
                .append("\n\n");
        for (Item it : loadItems(prefs)) {
            sb.append("• ").append(it.name).append(": ");
            if (it.nextKm <= 0) {
                sb.append("não agendado\n");
            } else if (odo > 0) {
                long rem = Math.round(it.nextKm - odo);
                sb.append("próxima em ").append(it.nextKm).append(" km (")
                        .append(rem <= 0 ? "VENCIDA há " + Math.abs(rem) + " km" : "faltam " + rem + " km")
                        .append(")\n");
            } else {
                sb.append("próxima em ").append(it.nextKm).append(" km\n");
            }
        }
        return sb.toString().trim();
    }

    /** Exporta todas as preferências do launcher para JSON legível. */
    static String exportPrefsJson(SharedPreferences prefs) throws Exception {
        JSONObject root = new JSONObject();
        root.put("schema", 1);
        root.put("exported_at", System.currentTimeMillis());
        JSONObject data = new JSONObject();
        for (Map.Entry<String, ?> e : prefs.getAll().entrySet()) {
            Object v = e.getValue();
            if (v == null) continue;
            JSONObject entry = new JSONObject();
            if (v instanceof Boolean) { entry.put("t", "b"); entry.put("v", v); }
            else if (v instanceof Integer) { entry.put("t", "i"); entry.put("v", v); }
            else if (v instanceof Long) { entry.put("t", "l"); entry.put("v", v); }
            else if (v instanceof Float) { entry.put("t", "f"); entry.put("v", ((Float) v).doubleValue()); }
            else if (v instanceof String) { entry.put("t", "s"); entry.put("v", v); }
            else continue;
            data.put(e.getKey(), entry);
        }
        root.put("prefs", data);
        return root.toString(2);
    }

    /** Restaura preferências a partir do JSON exportado. Retorna quantidade restaurada. */
    static int importPrefsJson(SharedPreferences prefs, String json) throws Exception {
        JSONObject root = new JSONObject(json);
        JSONObject data = root.getJSONObject("prefs");
        SharedPreferences.Editor ed = prefs.edit();
        int count = 0;
        Iterator<String> keys = data.keys();
        while (keys.hasNext()) {
            String k = keys.next();
            JSONObject entry = data.optJSONObject(k);
            if (entry == null) continue;
            String t = entry.optString("t", "");
            if ("b".equals(t)) { ed.putBoolean(k, entry.getBoolean("v")); count++; }
            else if ("i".equals(t)) { ed.putInt(k, entry.getInt("v")); count++; }
            else if ("l".equals(t)) { ed.putLong(k, entry.getLong("v")); count++; }
            else if ("f".equals(t)) { ed.putFloat(k, (float) entry.getDouble("v")); count++; }
            else if ("s".equals(t)) { ed.putString(k, entry.getString("v")); count++; }
        }
        ed.apply();
        return count;
    }
}
