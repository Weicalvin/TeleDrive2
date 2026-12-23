package com.drdisagree.teledrive.core.files;

import java.util.List;

interface IShizukuFileService {
    List<String> listSubfolders(String path);
    String stageCopy(String sourcePath, String destPath);
    void destroy() = 16777114;
}
