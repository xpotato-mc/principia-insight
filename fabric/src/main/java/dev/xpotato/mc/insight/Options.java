package dev.xpotato.mc.insight;
import java.nio.file.*;
import java.io.*;
import java.util.*;
import java.util.function.*;
import net.fabricmc.loader.api.FabricLoader;

public final class Options {
    private final Path file;
    private final Properties data=new Properties();
    public Options(String side) {
        file=FabricLoader.getInstance().getConfigDir().resolve("principia-insight-"+side+".properties");
        if(Files.exists(file)) try(var reader=Files.newBufferedReader(file)) { data.load(reader); }
        catch(IOException e) { throw new UncheckedIOException(e); }
    }
    public void save() {
        try(var writer=Files.newBufferedWriter(file)) { data.store(writer,"Principia Insight"); }
        catch(IOException e) { throw new UncheckedIOException(e); }
    }
    public final class Value<T> implements Supplier<T> {
        private T value;
        private final String key;
        Value(String key,T fallback,Function<String,T> parse) {
            this.key=key;
            T result=fallback;
            if(data.containsKey(key)) try { result=parse.apply(data.getProperty(key)); }
            catch(IllegalArgumentException ignored) { }
            set(result);
        }
        public T get() { return value; }
        public void set(T value) { this.value=value; data.setProperty(key,value.toString()); }
        public void save() { Options.this.save(); }
    }
    public Value<Boolean> define(String key,boolean value) { return new Value<>(key,value,Boolean::parseBoolean); }
    public Value<Integer> defineInRange(String key,int value,int min,int max) {
        return new Value<>(key,value,s->Math.clamp(Integer.parseInt(s),min,max));
    }
    public <E extends Enum<E>> Value<E> defineEnum(String key,E value) {
        return new Value<>(key,value,s->Enum.valueOf(value.getDeclaringClass(),s));
    }
}
