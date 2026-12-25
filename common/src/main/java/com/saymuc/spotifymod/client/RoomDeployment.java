package com.saymuc.spotifymod.client;

import java.io.IOException;
import java.util.Properties;

/** Distributor-level defaults; never accepts settings from a room or bundles credentials. */
final class RoomDeployment {
    private RoomDeployment(){}
    static String defaultAudioEndpoint(){
        try(var input=RoomDeployment.class.getResourceAsStream("/spotify-room-defaults.properties")){
            if(input==null)return "";
            Properties p=new Properties();p.load(input);
            String endpoint=p.getProperty("audio.endpoint","").strip();
            if(endpoint.isBlank()||!endpoint.startsWith("https://"))return "";
            return endpoint;
        }catch(IOException|RuntimeException e){return "";}
    }
}
