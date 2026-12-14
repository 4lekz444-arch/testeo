package com.rangosplus;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Datos guardados de un jugador: rango, caducidad y permisos propios. */
public final class PlayerData {

    /** id del rango o null si usa el rango por defecto. */
    public volatile String rank;
    /** Momento (epoch ms) en que caduca el rango, 0 = permanente. */
    public volatile long expires;
    public volatile String lastName = "";
    public final List<String> permissions = new CopyOnWriteArrayList<>();
}
