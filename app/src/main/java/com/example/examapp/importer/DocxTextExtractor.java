package com.example.examapp.importer;

import org.xml.sax.Attributes;
import org.xml.sax.InputSource;
import org.xml.sax.helpers.DefaultHandler;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import javax.xml.parsers.SAXParser;
import javax.xml.parsers.SAXParserFactory;

/**
 * 零外部依赖的 DOCX 正文文本提取器，读取 word/document.xml 中的段落和换行。
 */
public final class DocxTextExtractor {

    private static final int MAX_DOCUMENT_XML_BYTES = 20 * 1024 * 1024;

    /** 限制直接构造，统一从字节或流入口提取 DOCX 正文。 */
    private DocxTextExtractor() {
    }

    /** 从 DOCX 文件字节读取可用于 TXT 导入的正文。 */
    public static String extractText(byte[] docxBytes) throws IOException {
        if (docxBytes == null || docxBytes.length == 0) {
            throw new IOException("DOCX 文件为空");
        }
        return extractText(new ByteArrayInputStream(docxBytes));
    }

    /** 从流提取压缩包内正文 XML，再还原段落文本。 */
    public static String extractText(InputStream inputStream) throws IOException {
        if (inputStream == null) {
            throw new IOException("无法读取 DOCX 输入流");
        }
        byte[] documentXmlBytes = readDocumentXmlBytes(inputStream);
        if (documentXmlBytes == null) {
            throw new IOException("无效的 DOCX 文件：未找到正文内容");
        }
        return parseDocumentXml(documentXmlBytes);
    }

    /** 只从压缩包读取正文 XML，并按解压后的字节数限制读取量。 */
    private static byte[] readDocumentXmlBytes(InputStream inputStream) throws IOException {
        try (ZipInputStream zip = new ZipInputStream(inputStream)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if ("word/document.xml".equals(entry.getName())) {
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    byte[] buffer = new byte[4096];
                    int total = 0;
                    int read;
                    while ((read = zip.read(buffer)) != -1) {
                        total += read;
                        if (total > MAX_DOCUMENT_XML_BYTES) {
                            throw new IOException("DOCX 正文过大，超过 20MB 限制");
                        }
                        out.write(buffer, 0, read);
                    }
                    return out.toByteArray();
                }
            }
        }
        return null;
    }

    /** 解析 Word 正文 XML，将文字、换行和制表符转换为纯文本。 */
    private static String parseDocumentXml(byte[] xmlBytes) throws IOException {
        try {
            SAXParserFactory factory = SAXParserFactory.newInstance();
            factory.setNamespaceAware(true);
            try {
                factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
                factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
                factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            } catch (Exception ignored) {
                // 部分 Android XML 解析器不支持全部 Xerces 特性，已在 resolveEntity 阻断外部实体。
            }

            SAXParser parser = factory.newSAXParser();
            final StringBuilder documentText = new StringBuilder();
            final StringBuilder currentParagraph = new StringBuilder();
            final boolean[] inTextNode = {false};

            DefaultHandler handler = new DefaultHandler() {
                /** 拦截 XML 外部实体，避免解析时访问外部内容。 */
                @Override
                public InputSource resolveEntity(String publicId, String systemId) {
                    return new InputSource(new StringReader(""));
                }

                /** 根据 Word XML 元素记录文本、换行或制表符的处理状态。 */
                @Override
                public void startElement(String uri, String localName, String qName, Attributes attributes) {
                    String name = effectiveName(localName, qName);
                    if ("t".equals(name)) {
                        inTextNode[0] = true;
                    } else if ("tab".equals(name)) {
                        currentParagraph.append('\t');
                    } else if ("br".equals(name) || "cr".equals(name)) {
                        currentParagraph.append('\n');
                    }
                }

                /** 把目前处于文本区域的字符添加到正文。 */
                @Override
                public void characters(char[] ch, int start, int length) {
                    if (inTextNode[0]) {
                        currentParagraph.append(ch, start, length);
                    }
                }

                /** 在段落等元素结束时更新文本状态并补齐分隔换行。 */
                @Override
                public void endElement(String uri, String localName, String qName) {
                    String name = effectiveName(localName, qName);
                    if ("t".equals(name)) {
                        inTextNode[0] = false;
                    } else if ("p".equals(name)) {
                        if (currentParagraph.length() > 0) {
                            if (documentText.length() > 0) {
                                documentText.append('\n');
                            }
                            documentText.append(currentParagraph);
                            currentParagraph.setLength(0);
                        }
                    }
                }
            };

            parser.parse(new ByteArrayInputStream(xmlBytes), handler);
            if (currentParagraph.length() > 0) {
                if (documentText.length() > 0) {
                    documentText.append('\n');
                }
                documentText.append(currentParagraph);
            }
            return documentText.toString().trim();
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("解析 DOCX 正文失败：" + e.getMessage(), e);
        }
    }

    /** 优先取 XML 局部名，必要时从带前缀的名称中提取。 */
    private static String effectiveName(String localName, String qName) {
        if (localName != null && !localName.isEmpty()) {
            return localName;
        }
        if (qName == null) {
            return "";
        }
        int colon = qName.indexOf(':');
        return colon >= 0 ? qName.substring(colon + 1) : qName;
    }
}
