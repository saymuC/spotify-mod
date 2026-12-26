package com.saymuc.spotifymod.client;

import java.util.List;
final class PlayerLayoutChecks {
    private static void check(boolean value,String label){if(!value)throw new AssertionError(label);}
    public static void main(String[] args){
        for(int[] size:new int[][]{{240,160},{320,180},{427,240},{640,360},{854,480},{1024,256}}){
            var l=PlayerScreenLayout.of(size[0],size[1]);
            check(l.roomsX()>=0,"header starts on screen");
            check(l.roomsX()+l.roomsW()<l.settingsX(),"rooms beside settings");
            check(l.settingsX()+l.settingsW()<l.closeX(),"settings beside close");
            check(l.closeX()+22<=l.width(),"close on screen");
            check(l.listX()+l.listW()<l.playerX(),"distinct columns");
            check(l.progressY()+16<=l.controlsY(),"controls below timestamps");
            for(int i=0;i<4;i++){
                check(l.transportW(i)>0,"positive transport size");
                check(l.transportX(i)+l.transportW(i)<=l.playerX()+l.playerW(),"transport inside player");
                if(i<3)check(l.transportX(i)+l.transportW(i)<=l.transportX(i+1),"distinct controls");
            }
            check(l.controlsY()+30<=l.volumeY(),"room for key labels");
            check(l.volumeY()+20<=l.lyricsY(),"lyrics below volume");
            check(l.lyricsBottom()<=l.height(),"lyrics stay on screen");
        }
        check(DisplayText.clean("A\u00A0B\u202FC\u2009D\u200BE\uFEFF F").equals("A B C D E F"),"unicode separators");
        check(DisplayText.clean("Cafe\u0301, coração!").equals("Café, coração!"),"accents preserved");
        check(TextWrap.wrap("um\u00A0dois\u202Ftrês",7,String::length).equals(List.of("um dois","três")),"wrap sanitized whitespace");
        check(DisplayText.fit("A\uD83D\uDE00B",2,s->s.codePointCount(0,s.length())).equals("A\uD83D\uDE00"),"safe fitting");
        check(RoomDeployment.defaultAudioEndpoint().isEmpty(),"standard build does not supply an unknown audio origin");
        System.out.println("Player layout and Unicode checks passed.");
    }
}
