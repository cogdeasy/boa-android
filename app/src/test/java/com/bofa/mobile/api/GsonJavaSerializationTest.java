package com.bofa.mobile.api;

import com.google.gson.Gson;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InvalidObjectException;
import java.io.ObjectInputStream;
import java.io.ObjectStreamClass;
import java.io.ObjectStreamConstants;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

/** Gson's internal types must refuse Java native deserialisation (CVE-2022-25647, fixed in 2.8.9). */
public class GsonJavaSerializationTest {

    @Test
    public void linkedTreeMapRejectsJavaDeserialisation() throws Exception {
        Class<?> linkedTreeMap = new Gson().fromJson("{\"a\":1}", Object.class).getClass();
        assertEquals("com.google.gson.internal.LinkedTreeMap", linkedTreeMap.getName());

        byte[] stream = bareObjectStream(linkedTreeMap);
        try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(stream))) {
            Object read = in.readObject();
            fail("Deserialised " + read.getClass().getName() + " from an untrusted stream");
        } catch (InvalidObjectException expected) {
            // Gson 2.8.9+ rejects the stream.
        }
    }

    /** A hand-built stream naming the class directly, as an attacker would send it. */
    private static byte[] bareObjectStream(Class<?> type) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeShort(ObjectStreamConstants.STREAM_MAGIC);
        out.writeShort(ObjectStreamConstants.STREAM_VERSION);
        out.writeByte(ObjectStreamConstants.TC_OBJECT);
        out.writeByte(ObjectStreamConstants.TC_CLASSDESC);
        out.writeUTF(type.getName());
        out.writeLong(ObjectStreamClass.lookup(type).getSerialVersionUID());
        out.writeByte(ObjectStreamConstants.SC_SERIALIZABLE);
        out.writeShort(0);
        out.writeByte(ObjectStreamConstants.TC_ENDBLOCKDATA);
        out.writeByte(ObjectStreamConstants.TC_NULL);
        out.flush();
        return bytes.toByteArray();
    }
}
