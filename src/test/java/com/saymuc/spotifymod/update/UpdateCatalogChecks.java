package com.saymuc.spotifymod.update;

import java.nio.file.Files;
import java.nio.file.Paths;
import static com.saymuc.spotifymod.update.UpdateCatalog.*;

/** Standalone assertions also invoked by the Gradle JUnit suite. */
public final class UpdateCatalogChecks {
    private static void check(boolean v){if(!v)throw new AssertionError("Update catalog assertion failed");}
    private static void reject(Runnable task){try{task.run();}catch(RuntimeException expected){return;}throw new AssertionError("Invalid metadata accepted");}
    private static String row(String target,String channel,String version,String link){
        return "{\"target\":\""+target+"\",\"channel\":\""+channel+"\",\"version\":\""+version+"\",\"links\":{\"github\":\""+link+"\"}}";
    }
    private static String catalog(String rows){return "{\"schema\":1,\"enabled\":true,\"releases\":["+rows+"]}";}
    public static void main(String[] args)throws Exception{
        check(Target.fromPlatform("FABRIC_1.21.11")==Target.FABRIC);
        check(Target.fromPlatform("FORGE_1.8.9")==Target.FORGE);
        check(Target.fromPlatform("FABRIC_1.18.2")==null);
        check(Target.fromPlatform(null)==null);

        String github="https://github.com/saymuC/spotify-mod/releases/tag/v0.2.0";
        String fabric=row(Target.FABRIC.id,"release","0.2.0",github),forge=row(Target.FORGE.id,"alpha","0.1.1",github);
        check(compare("0.10.0","0.9.9")>0);check(compare("1.0.0","0.99.99")>0);check(compare("0.1.0","0.1.0")==0);
        reject(()->compare("0.1.0-alpha","0.1.0"));reject(()->compare("0.01.0","0.1.0"));reject(()->compare("9999999999.1.0","0.1.0"));
        String both=catalog(fabric+","+forge);
        check(read(both,Target.FABRIC,"0.1.0").version.equals("0.2.0"));
        check(read(both,Target.FORGE,"0.1.0").version.equals("0.1.1"));
        check(read(both,Target.FABRIC,"0.2.0").status==Status.CURRENT);
        check(read(both,Target.FABRIC,"0.3.0").status==Status.CURRENT);
        check(read(catalog(forge),Target.FABRIC,"0.1.0").status==Status.DISABLED);
        check(read(catalog(fabric.replace("release","alpha")),Target.FABRIC,"0.1.0").status==Status.DISABLED);
        check(read("{\"schema\":1,\"enabled\":false,\"releases\":[]}",Target.FABRIC,"0.1.0").status==Status.DISABLED);
        reject(()->read(catalog(fabric+","+fabric),Target.FABRIC,"0.1.0"));
        reject(()->read("{\"schema\":2,\"enabled\":true}",Target.FABRIC,"0.1.0"));
        reject(()->read("{\"schema\":1,\"enabled\":\"true\"}",Target.FABRIC,"0.1.0"));
        reject(()->read(catalog(fabric.replace(github,"https://github.com.evil.example/saymuC/spotify-mod/releases")),Target.FABRIC,"0.1.0"));
        reject(()->read(catalog(fabric.replace(github,"https://github.com/another/repo/releases")),Target.FABRIC,"0.1.0"));
        for(String s:new String[]{"http://modrinth.com/mod/a","https://modrinth.com@evil.example/mod/a","https://modrinth.com:443/mod/a","https://modrinth.com/mod/a?redirect=x","https://modrinth.com/mod/%2e%2e"})
            reject(()->trustedLink("modrinth",s));
        check(trustedLink("modrinth","https://modrinth.com/mod/spotify-mod").getHost().equals("modrinth.com"));
        check(trustedLink("curseforge","https://www.curseforge.com/minecraft/mc-mods/spotify-mod").getHost().equals("www.curseforge.com"));
        String manifest=new String(Files.readAllBytes(Paths.get("distribution/updates.json")),java.nio.charset.StandardCharsets.UTF_8);
        for(Target target:Target.values())check(read(manifest,target,"0.1.0")!=null);
        String preview=new String(Files.readAllBytes(Paths.get("distribution/updates-preview.json")),java.nio.charset.StandardCharsets.UTF_8);
        String previewVersion=Files.readAllLines(Paths.get("gradle.properties")).stream().filter(line->line.startsWith("mod_version=")).findFirst().orElseThrow(AssertionError::new).split("=",2)[1].trim();
        for(Target target:Target.values()){
            Result available=readPreview(preview,target,"0.0.0");
            check(available.preview&&available.status==Status.AVAILABLE&&available.version.equals(previewVersion));
            check(readPreview(preview,target,previewVersion).status==Status.CURRENT);
            check(readPreview(preview,target,"999999999.0.0").status==Status.CURRENT);
            reject(()->read(preview,target,"0.1.0"));
            reject(()->readPreview(preview.replace("github.com/saymuC/spotify-mod/actions","github.com/other/repo/actions"),target,"0.1.0"));
        }
        System.out.println("PASS: preview and published version ordering, exact loader/channel isolation, disabled catalog and trusted release links");
    }
}
