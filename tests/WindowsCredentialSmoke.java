import java.nio.file.*;
import java.lang.reflect.*;
public class WindowsCredentialSmoke {
    public static void main(String[] args) throws Exception {
        Path root=Path.of(args[1]);
        String dummy="gsk_TestOnly1234567890_NO_REAL_CREDENTIAL";
        Class<?> c=Class.forName("com.deutschmeister.desktop.GroqCredential");
        Object obj=c.getField("INSTANCE").get(null);
        Method save=c.getMethod("save",Path.class,String.class),load=c.getMethod("load",Path.class);
        Path f=root.resolve("credentials/groq.dpapi");
        switch(args[0]){
            case "save": save.invoke(obj,root,dummy);if(!Files.isRegularFile(f)||Files.readString(f).contains(dummy))throw new AssertionError("Missing encrypted value");break;
            case "load": if(!dummy.equals(load.invoke(obj,root)))throw new AssertionError("DPAPI failed across process restart");break;
            case "remove": save.invoke(obj,root,"");if(Files.exists(f)||!"".equals(load.invoke(obj,root)))throw new AssertionError("Key removal failed");break;
            default: throw new AssertionError("unknown test");
        }
        System.out.println("DPAPI dummy test OK: "+args[0]);
    }
}
