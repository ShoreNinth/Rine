package com.thegrizzlylabs.sardineandroid.impl;

import com.thegrizzlylabs.sardineandroid.model.Prop;
import com.thegrizzlylabs.sardineandroid.model.Property;
import com.thegrizzlylabs.sardineandroid.model.Resourcetype;

import org.simpleframework.xml.convert.Converter;
import org.simpleframework.xml.convert.Registry;
import org.simpleframework.xml.convert.RegistryStrategy;
import org.simpleframework.xml.core.Persister;
import org.simpleframework.xml.stream.Format;
import org.simpleframework.xml.stream.InputNode;
import org.simpleframework.xml.stream.OutputNode;
import org.w3c.dom.Element;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

import javax.xml.namespace.QName;
import javax.xml.parsers.DocumentBuilderFactory;

/**
 * Sardine 的 XML/日期工具类。
 *
 * 说明：原版 APK 中该类被 R8 改名并挪到了 obfuscated 包 i8.b（同时把内部转换器拆到 i8.a），
 * 这里按库的上游结构还原到 impl 包内。
 */
public final class SardineUtil {

    private static final String[] DATE_FORMATS = {
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "EEE, dd MMM yyyy HH:mm:ss zzz",
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ssZ",
            "EEE MMM dd HH:mm:ss zzz yyyy",
            "EEEEEE, dd-MMM-yy HH:mm:ss zzz",
            "EEE MMMM d HH:mm:ss yyyy"
    };

    public static final DocumentBuilderFactory DOCUMENT_BUILDER_FACTORY = DocumentBuilderFactory.newInstance();

    private static final List<ThreadLocal<SimpleDateFormat>> DATE_FORMAT_CACHE;

    static {
        List<ThreadLocal<SimpleDateFormat>> cache = new ArrayList<>(DATE_FORMATS.length);
        for (int i = 0; i < DATE_FORMATS.length; i++) {
            cache.add(new ThreadLocal<SimpleDateFormat>());
        }
        DATE_FORMAT_CACHE = Collections.unmodifiableList(cache);
    }

    private SardineUtil() {
    }

    public static Persister newPersister() {
        Format format = new Format("<?xml version=\"1.0\" encoding=\"utf-8\"?>");
        Registry registry = new Registry();
        Persister persister = new Persister(new RegistryStrategy(registry), format);
        try {
            registry.bind(Prop.class, new NamespaceConverter(persister, Prop.class));
            registry.bind(Resourcetype.class, new NamespaceConverter(persister, Resourcetype.class));
            registry.bind(Property.class, Property.PropertyConverter.class);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        return persister;
    }

    public static Date parseDate(String str) throws ParseException {
        if (str == null) {
            return null;
        }
        Date date = null;
        for (int i = 0; i < DATE_FORMAT_CACHE.size(); i++) {
            ThreadLocal<SimpleDateFormat> threadLocal = DATE_FORMAT_CACHE.get(i);
            SimpleDateFormat format = threadLocal.get();
            if (format == null) {
                format = new SimpleDateFormat(DATE_FORMATS[i], Locale.US);
                format.setTimeZone(TimeZone.getTimeZone("UTC"));
                threadLocal.set(format);
            }
            try {
                date = format.parse(str);
                break;
            } catch (ParseException ignored) {
                // 尝试下一个格式
            }
        }
        return date;
    }

    public static QName createQName(Element element) {
        if (element.getNamespaceURI() == null) {
            return new QName("DAV:", element.getLocalName(), "D");
        }
        if (element.getPrefix() == null) {
            return new QName(element.getNamespaceURI(), element.getLocalName());
        }
        return new QName(element.getNamespaceURI(), element.getLocalName(), element.getPrefix());
    }

    /**
     * 原 i8.a：把 DAV: 命名空间写回元素的转换器。
     */
    public static final class NamespaceConverter implements Converter<Object> {

        private final Persister persister;
        private final Class<?> type;

        public NamespaceConverter(Persister persister, Class<?> type) {
            this.persister = persister;
            this.type = type;
        }

        @Override
        public Object read(InputNode node) throws Exception {
            return persister.read(type, node);
        }

        @Override
        public void write(OutputNode node, Object value) throws Exception {
            persister.write(value, node);
        }
    }
}
