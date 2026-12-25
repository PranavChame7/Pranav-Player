use std::io::{Read, Seek, SeekFrom};

pub const CHUNK_SIZE: usize = 65_536;

pub fn compute_opensubtitles_hash_from_chunks(
    file_size: u64,
    head_64k: &[u8],
    tail_64k: &[u8],
) -> Result<String, &'static str> {
    if file_size < CHUNK_SIZE as u64 {
        return Err("File must be at least 65536 bytes for 64-bit head/tail hash");
    }
    if head_64k.len() != CHUNK_SIZE || tail_64k.len() != CHUNK_SIZE {
        return Err("Head and tail slices must each be exactly 65536 bytes");
    }
    let mut hash: u64 = file_size;
    let (head_chunks, _) = head_64k.as_chunks::<8>();
    for chunk in head_chunks {
        hash = hash.wrapping_add(u64::from_le_bytes(*chunk));
    }
    let (tail_chunks, _) = tail_64k.as_chunks::<8>();
    for chunk in tail_chunks {
        hash = hash.wrapping_add(u64::from_le_bytes(*chunk));
    }
    Ok(format!("{hash:016x}"))
}

pub fn compute_opensubtitles_hash_from_reader<R: Read + Seek>(reader: &mut R) -> std::io::Result<String> {
    let file_size = reader.seek(SeekFrom::End(0))?;
    if file_size < CHUNK_SIZE as u64 {
        return Err(std::io::Error::new(std::io::ErrorKind::InvalidInput, "File smaller than 64 KiB"));
    }
    let mut head = [0u8; CHUNK_SIZE];
    let mut tail = [0u8; CHUNK_SIZE];
    reader.seek(SeekFrom::Start(0))?;
    reader.read_exact(&mut head)?;
    reader.seek(SeekFrom::Start(file_size - CHUNK_SIZE as u64))?;
    reader.read_exact(&mut tail)?;
    compute_opensubtitles_hash_from_chunks(file_size, &head, &tail)
        .map_err(|e| std::io::Error::new(std::io::ErrorKind::InvalidInput, e))
}

#[cfg(test)]
#[allow(clippy::unwrap_used, clippy::expect_used, clippy::indexing_slicing)]
mod tests {
    use super::*;

    #[test]
    fn hashes_zero_chunks_and_rejects_empty() {
        let zeros = vec![0u8; CHUNK_SIZE];
        assert_eq!(
            compute_opensubtitles_hash_from_chunks(4_294_967_296u64, &zeros, &zeros).unwrap(),
            "0000000100000000"
        );
        assert!(compute_opensubtitles_hash_from_chunks(0, &[], &[]).is_err());
    }
}
