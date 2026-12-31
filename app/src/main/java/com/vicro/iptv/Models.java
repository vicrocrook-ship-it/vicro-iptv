package com.vicro.iptv;
import java.util.*;
public class Models {
    public static class Category { public String id="", name=""; }
    public static class Item {
        public String id="", name="", icon="", categoryId="", ext="", type="live"; // live|movie|series|episode
        public String seriesId=""; public String season=""; public int episodeNum=0; public String normName=""; // nombre sin acentos, para buscar rápido // solo episodios: serie a la que pertenece
        public String plot="", genre="", year="", rating="", cast="", director="", duration="";
        public int num=0;
        public String key(){ return type+":"+id; }
    }
    public static class Episode {
        public String id="", title="", ext="mp4", season="1"; public int num=0;
    }
    public static class EpgEntry { public String title="", desc=""; public long start=0, end=0; }
    public static class Account {
        public String status="", expDate="", maxConn="", activeConn=""; public boolean auth=false;
    }
}
