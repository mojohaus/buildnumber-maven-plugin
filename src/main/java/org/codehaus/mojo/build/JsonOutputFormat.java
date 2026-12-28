package org.codehaus.mojo.build;

import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.Properties;

import com.google.gson.Gson;
import com.google.gson.stream.JsonWriter;

public class JsonOutputFormat extends OutputFormat {
    private static final Gson GSON = new Gson();

    @Override
    public boolean handles(String fileName) {
        return fileName.endsWith(".json");
    }

    @Override
    public void write(Properties props, OutputStream out) throws IOException {
        try (JsonWriter jsonWriter = GSON.newJsonWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8))) {
            jsonWriter.beginObject();
            for (Object key : props.keySet()) {
                String name = (String) key;
                jsonWriter.name(name);
                jsonWriter.value(props.getProperty(name));
            }
            jsonWriter.endObject();
            jsonWriter.flush();
        }
    }
}
