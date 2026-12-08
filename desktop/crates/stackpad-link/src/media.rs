//! Where pictures and recordings are kept, as the sync sees it.

use std::collections::BTreeMap;
use std::fs;
use std::io;
use std::path::PathBuf;

pub trait MediaDir {
    fn has(&self, name: &str) -> bool;
    fn read(&self, name: &str) -> io::Result<Vec<u8>>;
    /// Stores a file. The caller has checked that the name is safe and not taken.
    fn write(&mut self, name: &str, bytes: &[u8]) -> io::Result<()>;
}

/// Media files in a folder on disk.
pub struct DirMedia {
    dir: PathBuf,
}

impl DirMedia {
    pub fn new(dir: PathBuf) -> Self {
        DirMedia { dir }
    }
}

impl MediaDir for DirMedia {
    fn has(&self, name: &str) -> bool {
        self.dir.join(name).is_file()
    }
    fn read(&self, name: &str) -> io::Result<Vec<u8>> {
        fs::read(self.dir.join(name))
    }
    fn write(&mut self, name: &str, bytes: &[u8]) -> io::Result<()> {
        fs::create_dir_all(&self.dir)?;
        fs::write(self.dir.join(name), bytes)
    }
}

/// Media files in memory (for tests).
#[derive(Default)]
pub struct MemoryMedia {
    pub files: BTreeMap<String, Vec<u8>>,
}

impl MediaDir for MemoryMedia {
    fn has(&self, name: &str) -> bool {
        self.files.contains_key(name)
    }
    fn read(&self, name: &str) -> io::Result<Vec<u8>> {
        self.files
            .get(name)
            .cloned()
            .ok_or_else(|| io::Error::new(io::ErrorKind::NotFound, name.to_string()))
    }
    fn write(&mut self, name: &str, bytes: &[u8]) -> io::Result<()> {
        self.files.insert(name.to_string(), bytes.to_vec());
        Ok(())
    }
}
