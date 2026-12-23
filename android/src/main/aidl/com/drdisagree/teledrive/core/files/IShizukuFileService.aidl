package com.drdisagree.teledrive.core.files;

interface IShizukuFileService {
    String[] listSubfolders(String path);
    String stageCopy(String sourcePath, String destPath);
}
