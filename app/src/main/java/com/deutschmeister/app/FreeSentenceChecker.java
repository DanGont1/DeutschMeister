package com.deutschmeister.app;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.List;
import java.util.Locale;

/**
 * Conservative offline assessment for open sentences.
 * Never treats a lexical match or connector position as a full proof of grammar.
 * Supports a few exact, reviewed mini-patterns and accepted alternative sentences.
 * Other free responses remain ungraded; no coin deduction or invented corrections.
 */
public final class FreeSentenceChecker {
    public static final int VERIFIED=1, UNCERTAIN=0, INVALID=-1;
    public static final class Result {
        public final int state;
        public final String message;
        Result(int state,String message){this.state=state;this.message=message;}
    }
    private FreeSentenceChecker(){}
    public static String norm(String value){
        if(value==null)return "";
        return value.trim().replaceAll("[.!?]+$","").replaceAll("\\s+"," ").toLowerCase(Locale.GERMAN);
    }
    public static String skill(JSONObject card){
        if(card==null)return "";
        String model=card.optString("model","").toLowerCase(Locale.GERMAN);
        String title=card.optString("title","").toLowerCase(Locale.GERMAN);
        String[] connectors={"obwohl","weil","dass","wenn","bevor","nachdem","damit","während","falls"};
        for(String c:connectors){if(model.matches("(?s).*\\b"+c+"\\b.*") || title.matches("(?s).*\\b"+c+"\\b.*"))return c;}
        if(title.matches("(?s).*\\bsein\\b.*") || model.matches("(?s).*\\b(ich bin|du bist|er ist|sie ist|wir sind|ihr seid)\\b.*"))return "sein";
        if(title.matches("(?s).*\\bhaben\\b.*") || model.matches("(?s).*\\b(ich habe|du hast|er hat|sie hat|wir haben|ihr habt)\\b.*"))return "haben";
        return "";
    }
    public static String prompt(JSONObject card){
        String word=skill(card);
        if(word.isEmpty())return "Schreibe einen eigenen Satz zum Thema: "+card.optString("title","Beruf und Alltag");
        if("sein".equals(word)||"haben".equals(word))return "Bilde einen EIGENEN Satz mit dem Verb »"+word+"« im Präsens.";
        return "Bilde einen EIGENEN Satz mit »"+word+"«. Achte auf die Wortstellung.";
    }
    private static boolean sameVerified(String typed,JSONObject candidate){
        if(norm(typed).equals(norm(candidate.optString("model"))))return true;
        JSONArray accepted=candidate.optJSONArray("accepted");
        if(accepted!=null)for(int j=0;j<accepted.length();j++)if(norm(typed).equals(norm(accepted.optString(j))))return true;
        return false;
    }
    public static Result check(JSONObject original,String sentence,List<JSONObject> candidates){
        String text=sentence==null?"":sentence.trim();
        String target=skill(original);
        if(text.length()<8 || text.split("\\s+").length<3)
            return new Result(INVALID,"Schreibe bitte einen vollständigen Satz mit mindestens drei Wörtern.");
        if(!target.isEmpty()&&!text.toLowerCase(Locale.GERMAN).matches("(?s).*\\b"+target+"\\b.*")
            && !("sein".equals(target)&&text.matches("(?iu).*(\\bbin\\b|\\bbist\\b|\\bist\\b|\\bsind\\b|\\bseid\\b).*"))
            && !("haben".equals(target)&&text.matches("(?iu).*(\\bhabe\\b|\\bhast\\b|\\bhat\\b|\\bhaben\\b|\\bhabt\\b).*")))
            return new Result(INVALID,"Die verlangte Form »"+target+"« fehlt. Versuche es erneut.");
        if(candidates!=null)for(JSONObject c:candidates){
            if(c==null || c.optString("id").startsWith("PERSONAL"))continue;
            if(target.equals(skill(c)) && sameVerified(text,c))
                return new Result(VERIFIED,"✓ Eine andere, bereits geprüfte Beispielsatz-Variante ist korrekt.");
        }
        // Highly constrained independent mini-templates: acceptable without a language model.
        if("sein".equals(target) && text.matches("(?u)^(Ich bin|Du bist|Er ist|Sie ist|Wir sind|Ihr seid) (müde|glücklich|krank|bereit|zufrieden|pünktlich|gesund|nervös|hier|da|zu Hause)[.!?]?$"))
            return new Result(VERIFIED,"✓ Verbkonjugation und dieser geprüfte kurze Satz sind korrekt.");
        if("haben".equals(target) && text.matches("(?u)^(Ich habe|Du hast|Er hat|Sie hat|Wir haben|Ihr habt) (Zeit|Hunger|Durst|Glück|Angst|Ferien|Pause|frei)[.!?]?$"))
            return new Result(VERIFIED,"✓ Verbkonjugation und dieser geprüfte kurze Satz sind korrekt.");
        // Recognize obvious clause-order errors but do NOT label other arbitrary sentences correct.
        if(!target.isEmpty() && !target.equals("sein") && !target.equals("haben")){
            if(text.matches("(?iu).*[, ]\\s*"+target+"\\s+(ich|du|wir|er|sie|es)\\s+(habe|hat|haben|bin|bist|ist|sind|muss|kann|will|werde|wird|brauche|braucht|gehe|geht|lerne|lernt|arbeite|arbeitet)\\b.*"))
                return new Result(UNCERTAIN,"Der Konnektor ist da, aber prüfe die Verbendstellung. Offline kann ich den ganzen Satz nicht sicher bewerten.");
        }
        return new Result(UNCERTAIN,"Die Formulierung ist eigenständig. Eine vollständige Grammatikprüfung ist offline noch nicht zuverlässig möglich. Keine Münzen verloren! Vergleiche sie mit den Beispielen und speichere sie zur späteren Kontrolle.");
    }
}
