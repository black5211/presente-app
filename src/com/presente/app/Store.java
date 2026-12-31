package com.presente.app;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

/** Frases y ajustes, guardados en el teléfono. */
class Store {
    static final String[] CATS = {"PERSONAS", "FAMILIA Y AMIGOS", "TRABAJO", "OBJETIVOS", "PARA MÍ", "COMUNICACIÓN", "MI FORMA DE SER", "HÁBITOS"};
    static final int[] COLORS = {0xFFFF7A9A, 0xFFFFB84D, 0xFF4DE1FF, 0xFFC9F31D, 0xFFC7A6FF, 0xFF5CF2B8, 0xFFFFE066, 0xFFFF8A5C};
    static final String[] SCENES = {"Aurora", "Nieve", "Noche", "Cancha", "Mis fotos",
            "Playa de noche", "Playa al atardecer", "Aurora boreal", "Medusas de colores", "Islas flotantes",
            "Playa de día", "Amanecer", "Globos de día", "Automático según la hora",
            "Neón: playa de noche", "Neón: atardecer", "Neón: bosque mágico"};
    static final String[] TIMES = {"Cada vez que miro el celu", "Cada 1 hora", "Cada 3 horas", "Cada 12 horas", "Una vez por día"};
    static final long[] MILLIS = {0L, 3600000L, 10800000L, 43200000L, 86400000L};

    static class Phrase {
        String text, photo; int cat; boolean on;
        Phrase(String t, int c, boolean o) { text = t; cat = c; on = o; }
    }

    static final int AUTO = 13;

    /** Al pasar a la versión 8 se activa el modo según la hora, salvo que use sus fotos. */
    static void migrateScene(Context c) {
        SharedPreferences s = prefs(c);
        if (s.getBoolean("auto8", false)) return;
        SharedPreferences.Editor e = s.edit().putBoolean("auto8", true);
        if (s.getInt("scene", 0) != 4) e.putInt("scene", AUTO);
        e.apply();
    }

    /** Paisaje que corresponde a esta hora; dentro de cada momento va rotando cada media hora. */
    static int byHour() {
        int hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        int[] options = hour >= 5 && hour < 8 ? new int[]{15}          // amanecer
                : hour >= 8 && hour < 17 ? new int[]{10, 12}            // día
                : hour >= 17 && hour < 20 ? new int[]{15}               // atardecer
                : new int[]{14, 16};                                    // noche
        return options[(int) (System.currentTimeMillis() / 1800000L % options.length)];
    }

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("presente", Context.MODE_PRIVATE); }

    static List<Phrase> load(Context c) {
        List<Phrase> out = new ArrayList<Phrase>();
        String raw = prefs(c).getString("phrases", null);
        if (raw == null) {
            addKnown(out);
            addFranco(out);
            prefs(c).edit().putInt("set", 7).apply();
            save(c, out);
            return out;
        }
        try {
            JSONArray a = new JSONArray(raw);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Phrase p = new Phrase(o.getString("t"), o.getInt("c"), o.getBoolean("on"));
                p.photo = o.optString("p", null);
                out.add(p);
            }
        } catch (Exception e) {
            android.util.Log.e("Presente", "frases", e);
            return out;
        }
        if (prefs(c).getInt("set", 1) < 2) upgrade(c, out);
        if (prefs(c).getInt("set", 1) < 4) useKnown(c, out);
        if (prefs(c).getInt("set", 1) < 5) dropTrivial(c, out);
        if (prefs(c).getInt("set", 1) < 6) dropSources(c, out);
        if (prefs(c).getInt("set", 1) < 7) { addFranco(out); prefs(c).edit().putInt("set", 7).apply(); save(c, out); }
        return out;
    }

    static void save(Context c, List<Phrase> list) {
        JSONArray a = new JSONArray();
        try {
            for (Phrase p : list) a.put(new JSONObject().put("t", p.text).put("c", p.cat).put("on", p.on).put("p", p.photo));
        } catch (Exception e) { android.util.Log.e("Presente", "guardar", e); }
        prefs(c).edit().putString("phrases", a.toString()).apply();
    }

    static List<Phrase> active(Context c) {
        List<Phrase> out = new ArrayList<Phrase>();
        for (Phrase p : load(c)) if (p.on) out.add(p);
        if (out.isEmpty()) out.add(new Phrase("Agregá tu primera frase en Presente.", 4, true));
        return out;
    }

    /** Frase que toca mostrar; avanza si ya pasó el tiempo elegido o si se fuerza. */
    static Phrase current(Context c, boolean force, boolean looked) {
        migrateScene(c);
        List<Phrase> list = active(c);
        SharedPreferences s = prefs(c);
        int i = s.getInt("index", 0);
        long last = s.getLong("changed", 0), now = System.currentTimeMillis();
        long every = MILLIS[s.getInt("every", 0)];
        boolean due = every == 0 ? looked && now - last > 20000 : now - last >= every;
        if (last == 0) s.edit().putLong("changed", now).apply();
        else if (force || due) { i++; s.edit().putInt("index", i).putLong("changed", now).apply(); }
        return list.get(i % list.size());
    }

    private static void addPrinciples(List<Phrase> out) {
        out.add(new Phrase("Escuchá para entender, no para contestar.\nSi ya estás armando tu respuesta, dejaste de escuchar.", 5, true));
        out.add(new Phrase("Notá antes de que te pidan.\nFrío, sed, incomodidad: mirá qué le pasa al otro.", 6, true));
        out.add(new Phrase("El silencio también comunica.\nAntes de reaccionar, respirá. No todo pide respuesta ya.", 5, true));
        out.add(new Phrase("Curiosidad antes que juicio.\nPreguntá cómo lo ve el otro y bancate la respuesta.", 6, true));
        out.add(new Phrase("Ordená la idea antes de hablar.\nSi no entra en una frase, todavía no está clara.", 5, true));
        out.add(new Phrase("Hacé lo que dijiste.\nLa confianza se arma con cosas chicas cumplidas.", 6, true));
        out.add(new Phrase("Menos detalle, más claridad.\nDecí lo esencial y dejá lugar para que pregunten.", 5, true));
        out.add(new Phrase("La calma se entrena.\nEntre lo que pasa y lo que hacés hay un espacio. Usalo.", 6, true));
        out.add(new Phrase("Naturalidad antes que perfección.\nCuando se ve forzado, la conexión se pierde.", 5, true));
        out.add(new Phrase("Agradecé en voz alta.\nLo bueno que pensás de alguien, decíselo.", 6, true));
        out.add(new Phrase("Hablale a quien tenés enfrente.\nUn alumno, un amigo y un sponsor no escuchan igual.", 5, true));
        out.add(new Phrase("Sos lo que repetís.\nNo esperes tener ganas: empezá chico, pero empezá.", 6, true));
        out.add(new Phrase("Un gesto solo no dice todo.\nNo adivines lo que piensa: preguntale.", 5, true));
        out.add(new Phrase("Corregí sin lastimar.\nHablá de lo que hizo, no de cómo es.", 5, true));
    }

    /** Versión 10: hábitos, comunicación y carácter. */
    private static void addMore(List<Phrase> out) {
        out.add(new Phrase("No subas la meta, mejorá el sistema.\nEl resultado lo decide lo que hacés un martes cualquiera.", 7, true));
        out.add(new Phrase("Cada acción es un voto.\nPreguntate quién querés ser y votá por él hoy.", 7, true));
        out.add(new Phrase("Primero validá, después resolvé.\nQuien se siente entendido recién ahí escucha.", 5, true));
        out.add(new Phrase("Empezá por solo dos minutos.\nUna página, una serie, un clip. El resto viene solo.", 7, true));
        out.add(new Phrase("La atención es un regalo caro.\nCelular boca abajo cuando alguien te habla.", 6, true));
        out.add(new Phrase("Diseñá tu entorno.\nLo bueno a la vista; lo que te distrae, a tres pasos más.", 7, true));
        out.add(new Phrase("Hacé la segunda pregunta.\nLa primera es cortesía. La segunda es interés.", 5, true));
        out.add(new Phrase("Fallar una vez es un accidente.\nLa regla: nunca dos seguidas.", 7, true));
        out.add(new Phrase("Contá la escena, no el resumen.\nDónde estabas, qué viste, qué sentiste. Ahí engancha.", 5, true));
        out.add(new Phrase("Enganchá un hábito a otro.\nDespués del café, escribo una idea para un video.", 7, true));
        out.add(new Phrase("En la cancha, una corrección por vez.\nTres juntas son ruido; una sola se aprende.", 2, true));
        out.add(new Phrase("No confundas apurado con importante.\nLo que importa casi nunca grita.", 6, true));
        out.add(new Phrase("Bajá la velocidad al final de la frase.\nQuien no se apura transmite seguridad.", 5, true));
        out.add(new Phrase("Acordate de lo que te contaron.\nPreguntar por eso una semana después vale oro.", 0, true));
        out.add(new Phrase("Mejorar un poco todos los días no se nota.\nHasta que un día se nota muchísimo.", 7, true));
        out.add(new Phrase("Antes de opinar, preguntate para qué.\nTener razón y hacer bien no siempre coinciden.", 6, true));
        out.add(new Phrase("Pedí lo que necesitás con claridad.\nLa indirecta deja al otro adivinando y a vos esperando.", 5, true));
        out.add(new Phrase("No esperes la fecha para escribir.\nUn audio corto a los tuyos hoy sostiene la distancia.", 1, true));
        out.add(new Phrase("Publicar le gana a perfeccionar.\nEl video que sale te enseña; el guardado, no.", 2, true));
        out.add(new Phrase("Lo que te molesta del otro, miralo dos veces.\nA veces habla más de vos que de él.", 6, true));
        out.add(new Phrase("Sumale algo que te guste a lo que te cuesta.\nTu podcast favorito, solo mientras entrenás.", 7, true));
        out.add(new Phrase("Decí «y» en lugar de «pero».\nEl «pero» borra todo lo que dijiste antes.", 5, true));
        out.add(new Phrase("Mirá quién quedó afuera.\nSumalo a la charla con una pregunta simple.", 0, true));
        out.add(new Phrase("Anotá lo que cumplís.\nVer la cadena da ganas de no cortarla.", 7, true));
    }

    /** Versión 11: solo ideas conocidas, con su origen. */
    private static void addKnown(List<Phrase> out) {
        out.add(new Phrase("Hecho es mejor que perfecto.", 6, true));
        out.add(new Phrase("La regla de los dos minutos.", 7, true));
        out.add(new Phrase("Nunca falles dos veces seguidas.", 7, true));
        out.add(new Phrase("Sistemas antes que metas.", 7, true));
        out.add(new Phrase("Cada acción es un voto por quién querés ser.", 7, true));
        out.add(new Phrase("Mejorá un 1% cada día.", 7, true));
        out.add(new Phrase("Hacelo obvio.", 7, true));
        out.add(new Phrase("Hacelo atractivo.", 7, true));
        out.add(new Phrase("Hacelo fácil.", 7, true));
        out.add(new Phrase("Hacelo satisfactorio.", 7, true));
        out.add(new Phrase("Después de lo que ya hago, sumo lo nuevo.", 7, true));
        out.add(new Phrase("Diseñá tu entorno.", 7, true));
        out.add(new Phrase("Improvisar no alcanza: prepará.", 5, true));
        out.add(new Phrase("Los detalles de más pierden a la gente.", 5, true));
        out.add(new Phrase("Variá el tono y el ritmo al hablar.", 5, true));
        out.add(new Phrase("Ordenar la información trae claridad.", 5, true));
        out.add(new Phrase("No se puede no comunicar.", 5, true));
    }

    /** Versión 14: frases de los videos de Franco Pisso. */
    private static void addFranco(List<Phrase> out) {
        out.add(new Phrase("El olvido es un insulto silencioso.", 0, true));
        out.add(new Phrase("Llamá a la gente por su nombre.", 0, true));
        out.add(new Phrase("La gente no recuerda lo que dijiste, sino cómo la hiciste sentir.", 0, true));
        out.add(new Phrase("Poné al otro en el centro un rato.", 0, true));
        out.add(new Phrase("Que tu silencio valga tanto como tu palabra.", 1, true));
        out.add(new Phrase("La mirada es un puente; el exceso, un muro.", 5, true));
        out.add(new Phrase("Saber escuchar es dejar que el otro termine de desarrollarse.", 5, true));
        out.add(new Phrase("Hablá sobre percepciones.", 5, true));
        out.add(new Phrase("Contexto, combinación y congruencia.", 5, true));
        out.add(new Phrase("No sos tan importante para los demás.", 4, true));
        out.add(new Phrase("Tenele más miedo a seguir como estás.", 4, true));
        out.add(new Phrase("No sos una nota: sos lo que hiciste para llegar.", 4, true));
        out.add(new Phrase("Uno se arrepiente de lo que no hace.", 3, true));
        out.add(new Phrase("Preparate antes de que llegue la oportunidad.", 3, true));
        out.add(new Phrase("No digas que lo vas a hacer: hacelo y después contalo.", 3, true));
        out.add(new Phrase("Dejá que tus logros hablen por vos.", 3, true));
        out.add(new Phrase("Vestite para lo que querés generar.", 6, true));
        out.add(new Phrase("Dejá de hablar mal de los demás.", 6, true));
        out.add(new Phrase("No hace falta tener ganas para hacerlo.", 7, true));
        out.add(new Phrase("Entrená la cabeza haciendo cosas difíciles.", 7, true));
        out.add(new Phrase("Dejá el teléfono y aburrite.", 7, true));
    }

    /** Saca las frases que había escrito la app (no las del usuario) y pone las conocidas. */
    private static void useKnown(Context c, List<Phrase> list) {
        List<Phrase> old = new ArrayList<Phrase>();
        addPrinciples(old);
        addMore(old);
        for (int i = list.size() - 1; i >= 0; i--)
            for (Phrase p : old)
                if (list.get(i).photo == null && list.get(i).text.equals(p.text)) { list.remove(i); break; }
        addKnown(list);
        prefs(c).edit().putInt("set", 4).apply();
        save(c, list);
    }

    /** Versión 12: saca los dichos que el usuario consideró triviales. */
    private static void dropTrivial(Context c, List<Phrase> list) {
        List<String> gone = java.util.Arrays.asList("Tenemos dos orejas y una sola boca.", "No es qué decís, sino cómo lo decís.", "La práctica hace al maestro.", "El que mucho abarca, poco aprieta.", "Menos es más.", "Gota a gota se llena el vaso.", "Se cosecha lo que se siembra.");
        for (int i = list.size() - 1; i >= 0; i--)
            if (list.get(i).photo == null && gone.contains(list.get(i).text)) list.remove(i);
        prefs(c).edit().putInt("set", 5).apply();
        save(c, list);
    }

    /** Versión 13: deja solo la frase, sin autor ni libro. */
    private static void dropSources(Context c, List<Phrase> list) {
        for (Phrase p : list)
            p.text = p.text.replaceAll("\\n(Hábitos atómicos|Idea de Franco Pisso|Paul Watzlawick)$", "")
                    .replaceAll("^(Primera|Segunda|Tercera|Cuarta) ley: h", "H");
        prefs(c).edit().putInt("set", 6).apply();
        save(c, list);
    }

    /** De la versión anterior: saca los ejemplos, deja lo que escribió el usuario y suma los principios. */
    private static void upgrade(Context c, List<Phrase> list) {
        List<Integer> samples = java.util.Arrays.asList(-1974935803, 642449787, -280772964, 304822072, -704843772);
        for (int i = list.size() - 1; i >= 0; i--)
            if (samples.contains(list.get(i).text.hashCode()) && list.get(i).photo == null) list.remove(i);
        addPrinciples(list);
        prefs(c).edit().putInt("set", 2).apply();
        save(c, list);
    }
}
