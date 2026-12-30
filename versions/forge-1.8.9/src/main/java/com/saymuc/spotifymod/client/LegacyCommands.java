package com.saymuc.spotifymod.client;

import net.minecraft.client.Minecraft;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraftforge.client.ClientCommandHandler;
import java.util.Arrays;
import java.util.List;

/** Same client-only /spotify commands as Fabric; never sent to an unmodded server. */
final class LegacyCommands extends CommandBase {
    static void register(){ClientCommandHandler.instance.registerCommand(new LegacyCommands());}
    @Override public String getCommandName(){return "spotify";}
    @Override public String getCommandUsage(ICommandSender sender){return "/spotify <login|ui|settings|hud|play|pause|resume|next|previous|volume|rooms|report|updates>";}
    @Override public int getRequiredPermissionLevel(){return 0;}
    @Override public void processCommand(ICommandSender sender,String[] args)throws CommandException{
        if(args.length==0)throw new CommandException(getCommandUsage(sender));
        Minecraft mc=Minecraft.getMinecraft();SpotifyService service=ForgeSpotifyMod.service();
        switch(args[0]){
            case "login":ForgeSpotifyMod.openNextTick(()->{
                var screen=SharedLegacyPlayerScreen.select(null);mc.displayGuiScreen(screen);
                if(screen instanceof SharedLegacyPlayerScreen)SharedLegacyPlayerScreen.login();
                else ((LegacyPlayerScreen)screen).login(false);
            });break;
            case "ui":ForgeSpotifyMod.openNextTick(()->mc.displayGuiScreen(SharedLegacyPlayerScreen.select(null)));break;
            case "settings":ForgeSpotifyMod.openNextTick(()->mc.displayGuiScreen(SharedLegacySettingsScreen.select(null)));break;
            case "updates":ForgeSpotifyMod.openNextTick(()->mc.displayGuiScreen(new LegacyUpdatesScreen(null)));break;
            case "report":ForgeSpotifyMod.openNextTick(()->mc.displayGuiScreen(new LegacyReportScreen(null)));break;
            case "rooms":ForgeSpotifyMod.openNextTick(()->PartyClient.get().open(null));break;
            case "hud":requireAllowed(service);ForgeSpotifyMod.prefs().update(p->p.withHud(!p.hudEnabled()));break;
            case "play":
                requireAllowed(service);
                if(args.length<2)throw new CommandException("/spotify play <URI ou link>");
                String link=String.join(" ",Arrays.copyOfRange(args,1,args.length));
                service.play(link,e->{if(e!=null)ClientPlatform.get().notice("Falha ao tocar a faixa.");});break;
            case "pause":requireAllowed(service);service.pause();break;
            case "resume":requireAllowed(service);service.resume();break;
            case "next":requireAllowed(service);service.next();break;
            case "previous":requireAllowed(service);service.previous();break;
            case "volume":requireAllowed(service);if(args.length!=2)throw new CommandException("/spotify volume <0-100>");
                service.setVolume(parseInt(args[1],0,100));break;
            default:throw new CommandException(getCommandUsage(sender));
        }
    }
    @Override public List<String> addTabCompletionOptions(ICommandSender sender,String[] args,net.minecraft.util.BlockPos pos){
        return args.length==1?getListOfStringsMatchingLastWord(args,"login","ui","settings","hud","play","pause","resume","next","previous","volume","rooms","report","updates"):java.util.Collections.emptyList();
    }
    private static void requireAllowed(SpotifyService service)throws CommandException{
        if(!service.playerMenusAllowed())throw new CommandException("Spotify Premium ou uma sala de música é necessário.");
    }
}
