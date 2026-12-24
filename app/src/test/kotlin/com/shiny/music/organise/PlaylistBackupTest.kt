package com.shiny.music.organise

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException

class PlaylistBackupTest {
    private val file = PlaylistBackupFile(
        folders = listOf(BackupFolder("f", "Gym")),
        playlists = listOf(BackupPlaylist("p", "Mix", folder = "f", songs = listOf("a", "a")), BackupPlaylist("s", "Smart", smart = SmartRules().encode())),
        songs = listOf(BackupSong("a", "Song", listOf(BackupArtist("x", "Artist")))),
    )

    @Test
    fun `a backup reads back as it was written`() = assertEquals(file, PlaylistBackupFile.decode(file.encode()))

    @Test
    fun `other files and newer backups are refused`() {
        assertThrows(IOException::class.java) { PlaylistBackupFile.decode("hello") }
        assertThrows(IOException::class.java) { PlaylistBackupFile.decode(file.copy(format = "other").encode()) }
        assertThrows(IOException::class.java) { PlaylistBackupFile.decode(file.copy(version = 2).encode()) }
    }

    @Test
    fun `restoring only adds what is missing`() {
        assertEquals(listOf("b", "a"), LocalSongMatch.additions(listOf("a", "c"), listOf("a", "b", "a")))
        assertEquals(emptyList<String>(), LocalSongMatch.additions(listOf("a", "b"), listOf("b", "a")))
    }

    @Test
    fun `a device song is found again under a new id, never by id alone`() {
        val song = BackupSong("content://1", "Song", listOf(BackupArtist("x", "Artist")), seconds = 200, local = true)
        val moved = LocalSongMatch.Candidate("content://9", "song", "artist", 201)
        val stranger = LocalSongMatch.Candidate("content://1", "Another", "Artist", 200)
        assertEquals("content://9", LocalSongMatch.find(song, listOf(stranger, moved)))
        assertNull(LocalSongMatch.find(song, listOf(stranger)))
    }
}
