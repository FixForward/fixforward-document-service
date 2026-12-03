package com.fixforward.document.service;

import java.io.InputStream;

import com.fixforward.document.entity.Document;

public record DocumentDownload(
        Document document,
        InputStream inputStream
) {
}