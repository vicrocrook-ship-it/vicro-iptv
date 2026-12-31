package com.vicro.iptv;
import static org.junit.Assert.*;
import android.view.View;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class SeriesNavigationTest {
    Models.Item ep(String id,String season,int n){
        Models.Item e=new Models.Item(); e.id=id; e.type="episode"; e.seriesId="s1";
        e.season=season; e.episodeNum=n; e.ext="mp4"; e.name="Serie T"+season+" E"+n; e.plot="Episodio "+n; return e;
    }
    @Test public void backReturnsToSameSeriesAndNextOrder(){
        MainActivity a=Robolectric.buildActivity(MainActivity.class).create().start().resume().visible().get();
        Models.Item serie=new Models.Item(); serie.id="s1"; serie.name="Serie"; serie.type="series";
        a.seriesCtxItem=serie;
        a.seriesCtxSeasons.addAll(Arrays.asList("1","2"));
        a.seriesCtxEpisodes.put("1",Arrays.asList(ep("e1","1",1),ep("e2","1",2)));
        a.seriesCtxEpisodes.put("2",Collections.singletonList(ep("e3","2",1)));
        a.seriesCtxSeason="1"; a.seriesCtxEpisodeId="e2";
        assertEquals("e2",a.nextEpisodeAfter("e1").id);
        assertEquals("e3",a.nextEpisodeAfter("e2").id); // salto de temporada
        assertNull(a.nextEpisodeAfter("e3"));
        // Ficha desde contexto, sin red
        a.showSeriesDetail(serie);
        assertNotNull(a.rootFrame.findViewWithTag("episode:e2"));
        // Simular reproducción del episodio y ATRÁS
        a.seriesFromDetail=true; a.fullscreenOpen=true;
        a.nowPlaying=a.seriesCtxEpisodes.get("1").get(1); a.tab="series";
        a.returnFromOverlay();
        assertEquals("1",a.seriesCtxSeason);
        assertEquals("e2",a.seriesCtxEpisodeId);
        assertNotNull("BACK debe volver a la ficha, no al catálogo",
            a.rootFrame.findViewWithTag("episode:e2"));
    }
}
