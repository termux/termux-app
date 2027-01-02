package com.termux.shared.file;

import com.termux.shared.errors.Error;

import org.junit.Assert;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.io.File;
import java.nio.file.Files;

@RunWith(RobolectricTestRunner.class)
public class FileUtilsTest {

    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    @Test
    public void testClearDirectoryWithMissingReadPermission() throws Exception {
        checkClearDirectoryWithMissingPermission("-wx");
    }

    @Test
    public void testClearDirectoryWithMissingWritePermission() throws Exception {
        checkClearDirectoryWithMissingPermission("r-x");
    }

    @Test
    public void testClearDirectoryWithMissingExecutePermission() throws Exception {
        checkClearDirectoryWithMissingPermission("rw-");
    }

    /** Clear a directory that contains a symlink, like `~/storage`, after setting its permissions. */
    private void checkClearDirectoryWithMissingPermission(String permissions) throws Exception {
        File target = temporaryFolder.newFolder("target");
        File directory = temporaryFolder.newFolder("storage");
        Files.createSymbolicLink(new File(directory, "shared").toPath(), target.toPath());

        FileUtils.setFilePermissions(directory.getAbsolutePath(), permissions);

        Error error = FileUtils.clearDirectory(directory.getAbsolutePath());

        Assert.assertNull(String.valueOf(error), error);
        Assert.assertArrayEquals(new String[0], directory.list());
        Assert.assertNull(FileUtils.checkMissingFilePermissions(directory.getAbsolutePath(),
            FileUtils.APP_WORKING_DIRECTORY_PERMISSIONS, false));
        Assert.assertTrue(target.isDirectory());
    }

}
