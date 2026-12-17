package com.deutschmeister.core;
/** Three learning paths. Preserve existing stored identifiers; old C1/C2 tags require review. */
public enum StudyLevel {
    ALL("Alle Materialien · Verwaltung"), UNKNOWN("Noch nicht eingestuft"), A1_A2("A1–B1 · Anfänger"), B1_B2("B1–B2 · Mittelstufe"), BERUF("B2 Beruf–C1 · Beruf & Fortschritt"), C1_C2("C1–C2 · Altbestand (prüfen)");
    public final String title;
    StudyLevel(String title){this.title=title;}
    public static StudyLevel parse(String name){try{StudyLevel l=valueOf(name);return l==ALL?UNKNOWN:l;}catch(Exception e){return UNKNOWN;}}
    public static StudyLevel route(String name){StudyLevel l=parse(name);return l==A1_A2||l==B1_B2?l:BERUF;}
    public boolean matches(StudyLevel assigned){return this==ALL||this==assigned;}
    public static StudyLevel sourceLevel(String title){return title!=null&&title.startsWith("Prüfungstraining Deutsch-Test für den Beruf B2")?BERUF:UNKNOWN;}
    public boolean eligibleForB1Plan(){return this!=A1_A2;}
    public String planStore(){return this==A1_A2?"lernplan_anfaenger_v1":this==B1_B2?"lernplan_mittelstufe_v1":"lernplan_v1";}
    public int accent(){return this==A1_A2?0xff22694f:this==B1_B2?0xff245e91:0xff765299;}
    public String shortTitle(){switch(this){case A1_A2:return "A1–B1";case B1_B2:return "B1–B2";case BERUF:return "B2 Beruf–C1";case C1_C2:return "Altbestand";case UNKNOWN:return "Offen";default:return "Alle";}}
    public static int moduleAccent(String id){switch(id){
        case "DIKTAT":return 0xff245e91;case "HOEREN":return 0xff356e75;case "NAME":return 0xff4b568a;case "PHONE":return 0xff64588c;
        case "NOTES":return 0xff435b7e;case "PRESENT":return 0xff765299;case "WORDS":return 0xff22694f;case "GRAMMAR":return 0xff397054;
        case "SENTENCE":return 0xff4d6951;case "PARAPHRASE":case "PROFESSIONAL":return 0xff854f8a;case "FORUM":return 0xff865735;
        case "COMPLAINT":return 0xff90564f;case "DTB":return 0xff48647a;default:return 0xff36465d;}}
    public static StudyLevel[] categories(){return new StudyLevel[]{A1_A2,B1_B2,BERUF};}
    public static StudyLevel[] assignments(){return new StudyLevel[]{UNKNOWN,A1_A2,B1_B2,BERUF,C1_C2};}
    public boolean supports(String id){
        if("DIKTAT".equals(id)||"HOEREN".equals(id)||"NAME".equals(id)||"PHONE".equals(id))return true;
        if(this==BERUF)return true;
        if("WORDS".equals(id)||"GRAMMAR".equals(id)||"SENTENCE".equals(id))return true;
        return this==B1_B2&&"PARAPHRASE".equals(id);
    }
}
