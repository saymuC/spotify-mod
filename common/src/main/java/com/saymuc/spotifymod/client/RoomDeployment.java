package com.saymuc.spotifymod.client;

import java.net.URI;
import java.io.IOException;
import java.util.Properties;

/** Distributor defaults only; player settings never choose a network endpoint. */
final class RoomDeployment {
    private RoomDeployment(){}
    private static String property(String name){
        try(var input=RoomDeployment.class.getResourceAsStream("/spotify-room-defaults.properties")){
            if(input==null)return "";
            Properties p=new Properties();p.load(input);
            return p.getProperty(name,"").strip();
        }catch(IOException|RuntimeException e){return "";}
    }
    static String defaultAudioEndpoint(){
        String endpoint=property("audio.endpoint");
        return endpoint.startsWith("https://")?endpoint:"";
    }
    static String coordinatorUrl(){
        String url=property("coordinator.url");
        try{
            URI u=URI.create(url);String path=u.getPath();
            return "https".equals(u.getScheme())&&u.getHost()!=null&&u.getUserInfo()==null&&u.getRawQuery()==null&&u.getRawFragment()==null
                    &&(path==null||path.isEmpty()||path.equals("/"))?url:"";
        }
        catch(IllegalArgumentException e){return "";}
    }
}
