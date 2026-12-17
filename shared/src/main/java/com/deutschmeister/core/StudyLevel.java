package com.deutschmeister.core;
/** Explicit manual labels. Unknown content is never guessed or discarded. */
public enum StudyLevel {
    ALL("Alle Materialien"), UNKNOWN("Noch nicht eingestuft"), A1_A2("A1–A2 · Grundlagen"), B1_B2("B1–B2 · Mittelstufe"), BERUF("B2 Beruf · Berufssprache"), C1_C2("C1–C2 · Fortgeschrittene");
    public final String title;
    StudyLevel(String title){this.title=title;}
    public static StudyLevel parse(String name){try{StudyLevel l=valueOf(name);return l==ALL?UNKNOWN:l;}catch(Exception e){return UNKNOWN;}}
    public boolean matches(StudyLevel assigned){return this==ALL||this==assigned;}
    public boolean eligibleForB1Plan(){return this!=A1_A2;}
    public static StudyLevel[] categories(){return new StudyLevel[]{A1_A2,B1_B2,BERUF,C1_C2};}
    public static StudyLevel[] assignments(){return new StudyLevel[]{UNKNOWN,A1_A2,B1_B2,BERUF,C1_C2};}
}
