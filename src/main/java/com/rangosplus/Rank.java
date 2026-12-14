package com.rangosplus;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Un rango con su apariencia, permisos y herencia. */
public final class Rank {

    private final String id;
    private volatile String displayName;
    private volatile String prefix = "";
    private volatile String suffix = "";
    private volatile String nameColor = "&f";
    private volatile String chatColor = "&f";
    private volatile int weight = 0;
    private volatile boolean defaultRank = false;
    private final List<String> permissions = new CopyOnWriteArrayList<>();
    private final List<String> parents = new CopyOnWriteArrayList<>();

    public Rank(String id) {
        this.id = id;
        this.displayName = id;
    }

    public String getId() { return id; }
    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }
    public String getPrefix() { return prefix; }
    public void setPrefix(String prefix) { this.prefix = prefix; }
    public String getSuffix() { return suffix; }
    public void setSuffix(String suffix) { this.suffix = suffix; }
    public String getNameColor() { return nameColor; }
    public void setNameColor(String nameColor) { this.nameColor = nameColor; }
    public String getChatColor() { return chatColor; }
    public void setChatColor(String chatColor) { this.chatColor = chatColor; }
    public int getWeight() { return weight; }
    public void setWeight(int weight) { this.weight = weight; }
    public boolean isDefaultRank() { return defaultRank; }
    public void setDefaultRank(boolean defaultRank) { this.defaultRank = defaultRank; }
    public List<String> getPermissions() { return permissions; }
    public List<String> getParents() { return parents; }
}
