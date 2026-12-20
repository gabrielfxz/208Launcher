package br.gabriel.p208launcher;

import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Persistência de viagem atual, acumulador "desde o abastecimento",
 * estimativa de autonomia (tanque 55 L do Peugeot 208) e histórico de viagens.
 */
final class TripStore {

    static final double TANK_CAPACITY_L = 55.0;
    private static final int MAX_HISTORY = 20;

    static class TripRecord {
        final long timestampMs;
        final double distanceKm;
        final double fuelL;
        final long timeMs;
        final double costPerKm;
        final boolean ethanol;

        TripRecord(long timestampMs, double distanceKm, double fuelL, long timeMs,
                   double costPerKm, boolean ethanol) {
            this.timestampMs = timestampMs;
            this.distanceKm = distanceKm;
            this.fuelL = fuelL;
            this.timeMs = timeMs;
            this.costPerKm = costPerKm;
            this.ethanol = ethanol;
        }

        double avgKml() {
            return fuelL > 0.005 ? distanceKm / fuelL : 0;
        }

        String formattedDate() {
            return new SimpleDateFormat("dd/MM HH:mm", Locale.forLanguageTag("pt-BR"))
                    .format(new Date(timestampMs));
        }
    }

    /** Estima autonomia restante em km a partir do nível do tanque (%) e consumo médio. */
    static double estimateRangeKm(double fuelLevelPct, double avgKml) {
        if (Double.isNaN(fuelLevelPct) || fuelLevelPct <= 0 || avgKml <= 0.5) return Double.NaN;
        double remainingL = TANK_CAPACITY_L * (fuelLevelPct / 100.0);
        return remainingL * avgKml;
    }

    /** Salva um registro de viagem no histórico (se percorreu ao menos 0,2 km). */
    static void archiveTrip(SharedPreferences prefs, double distanceKm, double fuelL,
                            long timeMs, double fuelPrice, boolean ethanol) {
        if (distanceKm < 0.2) return;
        double avg = fuelL > 0.005 ? distanceKm / fuelL : 0;
        double costPerKm = avg > 0 ? fuelPrice / avg : 0;
        try {
            JSONArray arr = new JSONArray(prefs.getString("trip_history", "[]"));
            JSONObject obj = new JSONObject();
            obj.put("ts", System.currentTimeMillis());
            obj.put("km", distanceKm);
            obj.put("l", fuelL);
            obj.put("ms", timeMs);
            obj.put("cost", costPerKm);
            obj.put("eth", ethanol);
            JSONArray next = new JSONArray();
            next.put(obj);
            for (int i = 0; i < arr.length() && next.length() < MAX_HISTORY; i++) {
                next.put(arr.get(i));
            }
            prefs.edit().putString("trip_history", next.toString()).apply();
        } catch (Exception ignored) { }
    }

    /** Carrega o histórico de viagens salvo (mais recente primeiro). */
    static List<TripRecord> loadHistory(SharedPreferences prefs) {
        List<TripRecord> list = new ArrayList<TripRecord>();
        try {
            JSONArray arr = new JSONArray(prefs.getString("trip_history", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                list.add(new TripRecord(
                        o.optLong("ts", 0),
                        o.optDouble("km", 0),
                        o.optDouble("l", 0),
                        o.optLong("ms", 0),
                        o.optDouble("cost", 0),
                        o.optBoolean("eth", true)));
            }
        } catch (Exception ignored) { }
        return list;
    }

    static void clearHistory(SharedPreferences prefs) {
        prefs.edit().remove("trip_history").apply();
    }

    /**
     * Compara Etanol vs Gasolina usando as médias reais salvas no histórico
     * (quando existem viagens em ambos os combustíveis) ou a regra dos 70%.
     */
    static String fuelAdvice(SharedPreferences prefs, double priceEthanol, double priceGasoline) {
        List<TripRecord> list = loadHistory(prefs);
        double ethKm = 0, ethL = 0, gasKm = 0, gasL = 0;
        for (TripRecord r : list) {
            if (r.fuelL <= 0.05 || r.distanceKm < 1.0) continue;
            if (r.ethanol) { ethKm += r.distanceKm; ethL += r.fuelL; }
            else { gasKm += r.distanceKm; gasL += r.fuelL; }
        }
        Locale pt = Locale.forLanguageTag("pt-BR");
        if (ethL > 0.5 && gasL > 0.5) {
            double ethAvg = ethKm / ethL;
            double gasAvg = gasKm / gasL;
            double ethCost = priceEthanol / ethAvg;
            double gasCost = priceGasoline / gasAvg;
            String winner = ethCost <= gasCost ? "Etanol compensa" : "Gasolina compensa";
            return String.format(pt,
                    "%s (dados reais do seu 208)\nEtanol: %.1f km/L (R$ %.2f/km)\nGasolina: %.1f km/L (R$ %.2f/km)",
                    winner, ethAvg, ethCost, gasAvg, gasCost);
        }
        double ratio = priceGasoline > 0 ? (priceEthanol / priceGasoline) * 100.0 : 0;
        String winner = ratio <= 70.0 ? "Etanol compensa" : "Gasolina compensa";
        return String.format(pt,
                "%s (regra dos 70%% — rel. %.0f%%)\nEtanol R$ %.2f · Gasolina R$ %.2f\nSalve viagens em ambos para cálculo real.",
                winner, ratio, priceEthanol, priceGasoline);
    }
}
