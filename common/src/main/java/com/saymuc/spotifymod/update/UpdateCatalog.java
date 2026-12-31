package com.saymuc.spotifymod.update;

import com.google.gson.*;
import java.net.URI;
import java.util.*;
import java.util.regex.Pattern;

/** Public release metadata only. Never downloads or executes an update. */
public final class UpdateCatalog {
    public enum Target {
        FABRIC("fabric-1.21.11","release"), FORGE("forge-1.8.9","alpha");
        public final String id,channel;
        Target(String id,String channel){this.id=id;this.channel=channel;}
        /** Unknown game adapters must not receive another loader's update links. */
        public static Target fromPlatform(String platform){
            if("FABRIC_1.21.11".equals(platform))return FABRIC;
            if("FORGE_1.8.9".equals(platform))return FORGE;
            return null;
        }
    }
    public enum Status { DISABLED, CURRENT, AVAILABLE }
    public static final class Result {
        public final Status status;
        public final String version;
        public final Map<String,URI> links;
        public final boolean preview;
        private Result(Status status,String version,Map<String,URI> links,boolean preview){
            this.preview=preview;this.status=status;this.version=version;this.links=Collections.unmodifiableMap(new LinkedHashMap<>(links));
        }
    }
    private static final Pattern VERSION=Pattern.compile("(0|[1-9][0-9]{0,8})\\.(0|[1-9][0-9]{0,8})\\.(0|[1-9][0-9]{0,8})");
    private UpdateCatalog(){}
    /** Versions use the repository's numeric MAJOR.MINOR.PATCH convention; channel is separate. */
    public static int compare(String a,String b){
        if(!VERSION.matcher(a).matches()||!VERSION.matcher(b).matches())throw new IllegalArgumentException("Invalid version");
        String[] x=a.split("\\."),y=b.split("\\.");
        for(int i=0;i<3;i++){int c=Integer.compare(Integer.parseInt(x[i]),Integer.parseInt(y[i]));if(c!=0)return c;}
        return 0;
    }
    public static URI trustedLink(String provider,String url){
        URI uri=URI.create(url);
        if(!"https".equals(uri.getScheme())||uri.getHost()==null||uri.getUserInfo()!=null||uri.getPort()!=-1||uri.getQuery()!=null||uri.getFragment()!=null)
            throw new IllegalArgumentException("Invalid release link");
        String path=uri.getRawPath(),host=uri.getHost();
        boolean allowed="modrinth".equals(provider)&&"modrinth.com".equals(host)&&path.matches("/mod/[A-Za-z0-9_-]+/?")
                ||"curseforge".equals(provider)&&"www.curseforge.com".equals(host)&&path.matches("/minecraft/mc-mods/[A-Za-z0-9_-]+/?")
                ||"github".equals(provider)&&"github.com".equals(host)&&path.matches("/saymuC/spotify-mod/releases(?:/tag/[A-Za-z0-9._-]+)?/?");
        if(!allowed||Arrays.asList(path.split("/")).contains(".")||Arrays.asList(path.split("/")).contains(".."))throw new IllegalArgumentException("Untrusted release link");
        return uri;
    }
    private static String string(JsonObject object,String key){
        JsonElement e=object.get(key);if(e==null||!e.isJsonPrimitive()||!e.getAsJsonPrimitive().isString())throw new IllegalArgumentException("Invalid "+key);
        return e.getAsString();
    }
    public static Result read(String json,Target target,String installed){return read(json,target,installed,false);}
    public static Result readPreview(String json,Target target,String installed){return read(json,target,installed,true);}
    private static Result read(String json,Target target,String installed,boolean preview){
        compare(installed,installed);
        if(json.length()>32768)throw new IllegalArgumentException("Catalog too large");
        int depth=0;boolean quoted=false,escaped=false;
        for(int i=0;i<json.length();i++){
            char c=json.charAt(i);
            if(quoted){if(escaped)escaped=false;else if(c=='\\')escaped=true;else if(c=='"')quoted=false;}
            else if(c=='"')quoted=true;
            else if(c=='{'||c=='['){if(++depth>12)throw new IllegalArgumentException("Catalog nested too deeply");}
            else if(c=='}'||c==']'){if(--depth<0)throw new IllegalArgumentException("Invalid catalog");}
        }
        if(quoted||depth!=0)throw new IllegalArgumentException("Invalid catalog");
        JsonObject root=new JsonParser().parse(json).getAsJsonObject();
        JsonElement enabled=root.get("enabled"),schema=root.get("schema");
        if(schema==null||!schema.isJsonPrimitive()||!schema.getAsJsonPrimitive().isNumber()||!"1".equals(schema.getAsString())
                ||enabled==null||!enabled.isJsonPrimitive()||!enabled.getAsJsonPrimitive().isBoolean())
            throw new IllegalArgumentException("Invalid catalog schema");
        if(!enabled.getAsBoolean())return new Result(Status.DISABLED,"",Collections.emptyMap(),preview);
        JsonArray releases=root.getAsJsonArray("releases");
        if(releases==null||releases.size()>20)throw new IllegalArgumentException("Invalid release collection");
        Set<String> seen=new HashSet<>();
        Result result=new Result(Status.DISABLED,"",Collections.emptyMap(),preview);
        for(JsonElement row:releases){
            JsonObject release=row.getAsJsonObject();String id=string(release,"target"),channel=string(release,"channel"),version=string(release,"version");
            if(!seen.add(id))throw new IllegalArgumentException("Duplicate release target");
            if(!target.id.equals(id)||!target.channel.equals(channel))continue;
            int order=compare(version,installed);
            Map<String,URI> links=new LinkedHashMap<>();
            JsonObject raw=release.getAsJsonObject("links");
            for(Map.Entry<String,JsonElement> link:raw.entrySet()){
                String url=string(raw,link.getKey());
                if(preview){
                    if(!"github".equals(link.getKey())||!"https://github.com/saymuC/spotify-mod/actions".equals(url))throw new IllegalArgumentException("Invalid preview link");
                    links.put("github",URI.create(url));
                }else links.put(link.getKey(),trustedLink(link.getKey(),url));
            }
            if(links.isEmpty())throw new IllegalArgumentException("No release links");
            result=new Result(order>0?Status.AVAILABLE:Status.CURRENT,version,links,preview);
        }
        return result;
    }
}
