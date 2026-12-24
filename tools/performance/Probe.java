package com.movieticket;
import com.movieticket.view.*;
import com.movieticket.util.*;
import com.movieticket.model.RecommendationData.Category;
import javax.swing.*;

import java.util.*;
import java.util.concurrent.*;
import java.nio.file.*;
/** Run only through measure-internal.ps1. Only timing numbers and class names are reported. */
public class Probe {
 static long start=System.nanoTime();
 static final Map<String,Long> stamps=new ConcurrentHashMap<>();
 static final java.util.concurrent.atomic.AtomicInteger db=new java.util.concurrent.atomic.AtomicInteger(),onEdt=new java.util.concurrent.atomic.AtomicInteger();
 static volatile LoginFrame login;
 static volatile UserDashboardFrame shell;
 public static void mark(String name){stamps.putIfAbsent(name,System.nanoTime());}
 public static void acquire(){db.incrementAndGet();if(SwingUtilities.isEventDispatchThread())onEdt.incrementAndGet();
   mark("db");}
 public static void painted(LoginFrame f,boolean finished){
   mark("paint");if(finished&&login==null)SwingUtilities.invokeLater(()->{if(f.getLoginButton().isEnabled()){mark("ready");login=f;}});
 }
 public static void painted(UserDashboardFrame f){mark("shell");shell=f;}
 public static void content(){SwingUtilities.invokeLater(()->mark("content"));}
 static void waitFor(String key)throws Exception{long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(90);while(!stamps.containsKey(key)){if(System.nanoTime()>end)throw new Exception(key);Thread.sleep(20);}}
 static long ms(String a,String b){return stamps.containsKey(a)&&stamps.containsKey(b)?TimeUnit.NANOSECONDS.toMillis(stamps.get(b)-stamps.get(a)):-1;}
 static long heap(){var r=Runtime.getRuntime();return (r.totalMemory()-r.freeMemory())/1048576;}
 static void run()throws Exception{
   stamps.put("start",start);Main.main(new String[0]);
   waitFor("ready");long initial=heap();
   String[] demo=Files.readAllLines(Path.of("database/sample_data.sql")).stream().filter(s->s.contains("'USER'")).findFirst().orElseThrow().split("'");
   SwingUtilities.invokeAndWait(()->{login.getUsernameField().setText(demo[1]);login.getPasswordField().setText(demo[3]);
   mark("click");login.getLoginButton().doClick(0);});
   waitFor("shell");waitFor("content");
   // Fixed sampling offset after the content marker, outside the timed login path.
   Thread.sleep(4000);
   long idle=heap(), threads=Thread.getAllStackTraces().size();
   int physical=DatabaseConnection.physical();int calls=db.get(),edt=onEdt.get();
   var engine=RecommendationService.SHARED;
   var owner=UserSession.getInstance().getCurrentUser();
   mark("rec");var page=engine.page(owner,Category.FOR_YOU,null);
   mark("repeat");engine.page(owner,Category.FOR_YOU,null);
   mark("hit");
   SwingUtilities.invokeAndWait(()->{mark("nav");shell.showCard("Recommendations");});
   SwingUtilities.invokeAndWait(()->mark("shown"));
   var original=CineBookTheme.getCurrentTheme();
   try {SwingUtilities.invokeAndWait(()->{mark("switch");CineBookTheme.setTheme(original==CineBookTheme.ThemeType.DARK?CineBookTheme.ThemeType.LIGHT:CineBookTheme.ThemeType.DARK);
   mark("switched");});} finally {SwingUtilities.invokeAndWait(()->CineBookTheme.setTheme(original));}
   System.out.println("METRIC theme="+ms("theme","themed")
           +" paint="+ms("start","paint")
           +" ready="+ms("start","ready")
           +" gap="+ms("paint","ready")
           +" db="+ms("db","connected")
           +" lookup="+ms("sql","verify")
           +" verify="+ms("verify","verified")
           +" auth="+ms("click","verified")
           +" shell="+ms("verified","shell")
           +" content="+ms("verified","content")
           +" sidebar="+ms("side","sided")
           +" poster="+ms("content","poster")
           +" heap="+initial
           +" idle="+idle
           +" threads="+threads
           +" physical="+physical
           +" connections="+calls
           +" edt="+edt
           +" coldRec="+ms("rec","repeat")
           +" cachedRec="+ms("repeat","hit")
           +" nav="+ms("nav","shown")
           +" themeSwitch="+ms("switch","switched")
           +" valid="+!page.offline());
   SwingUtilities.invokeAndWait(()->{shell.dispose();login.dispose();});
 }
 public static void main(String[] args) {
     if (!Arrays.equals(args, new String[]{"--demo"})) throw new IllegalArgumentException("Pass --demo to sign in.");
     try {
         run();
         System.exit(0);
     } catch (Throwable t) {
         System.out.println("Probe failure " + t.getClass().getName() + " " + t.getStackTrace()[0] + " " + stamps.keySet());
         System.exit(1);
     }
 }
}