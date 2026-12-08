//! Who this device is: an id, a name and a self-signed certificate made once and kept.

use std::fs;
use std::path::Path;

use crate::error::{LinkError, Result};
use crate::fingerprint;
use crate::random;

#[derive(Debug, Clone)]
pub struct Identity {
    pub device_id: String,
    pub device_name: String,
    pub cert_der: Vec<u8>,
    pub key_der: Vec<u8>,
}

impl Identity {
    /// A new identity with a fresh certificate.
    pub fn generate(device_name: &str) -> Result<Identity> {
        let certified = rcgen::generate_simple_self_signed(vec!["stackpad.local".to_string()])
            .map_err(|e| LinkError::Tls(e.to_string()))?;
        Ok(Identity {
            device_id: random::device_id(),
            device_name: device_name.to_string(),
            cert_der: certified.cert.der().as_ref().to_vec(),
            key_der: certified.key_pair.serialize_der(),
        })
    }

    pub fn fingerprint(&self) -> String {
        fingerprint::of_der(&self.cert_der)
    }

    /// Reads the identity stored in `dir`, making and saving one the first time.
    pub fn load_or_create(dir: &Path, device_name: &str) -> Result<Identity> {
        let id_file = dir.join("device-id.txt");
        let cert_file = dir.join("certificate.der");
        let key_file = dir.join("private-key.der");
        if let (Ok(id), Ok(cert), Ok(key)) = (
            fs::read_to_string(&id_file),
            fs::read(&cert_file),
            fs::read(&key_file),
        ) {
            return Ok(Identity {
                device_id: id.trim().to_string(),
                device_name: device_name.to_string(),
                cert_der: cert,
                key_der: key,
            });
        }
        fs::create_dir_all(dir)?;
        let identity = Identity::generate(device_name)?;
        fs::write(&cert_file, &identity.cert_der)?;
        fs::write(&key_file, &identity.key_der)?;
        fs::write(&id_file, &identity.device_id)?;
        Ok(identity)
    }
}
