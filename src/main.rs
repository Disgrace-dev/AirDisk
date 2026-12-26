use qrcode::{Color, QrCode};
use ring::{
    digest,
    rand::{SecureRandom, SystemRandom},
};
use rustls::{ServerConfig, ServerConnection, StreamOwned, pki_types::PrivatePkcs8KeyDer};
use std::{
    io::{self, Read, Write},
    net::TcpListener,
    sync::Arc,
    time::Duration,
};
type Result<T> = std::result::Result<T, Box<dyn std::error::Error>>;
fn hex(b: &[u8]) -> String {
    b.iter().map(|x| format!("{x:02x}")).collect()
}
fn frame(input: &mut impl Read) -> io::Result<Vec<u8>> {
    let mut h = [0; 4];
    input.read_exact(&mut h)?;
    let size = u32::from_le_bytes(h) as usize;
    if size == 0 || size > 1048600 {
        return Err(io::Error::other("invalid frame"));
    }
    let mut buf = vec![0; size];
    input.read_exact(&mut buf)?;
    Ok(buf)
}
fn send(output: &mut impl Write, buf: &[u8]) -> io::Result<()> {
    output.write_all(&(buf.len() as u32).to_le_bytes())?;
    output.write_all(buf)?;
    output.flush()
}
fn main() -> Result<()> {
    let ip = std::env::args()
        .nth(1)
        .ok_or("ip")?
        .parse::<std::net::Ipv4Addr>()?;
    let listener = TcpListener::bind((ip, 45841))?;
    let key = rcgen::generate_simple_self_signed(vec![ip.to_string()])?;
    let cert = key.cert.der().clone();
    let pin = hex(digest::digest(&digest::SHA256, &cert).as_ref());
    let cfg = Arc::new(
        ServerConfig::builder_with_provider(Arc::new(rustls::crypto::ring::default_provider()))
            .with_safe_default_protocol_versions()?
            .with_no_client_auth()
            .with_single_cert(
                vec![cert],
                PrivatePkcs8KeyDer::from(key.key_pair.serialize_der()).into(),
            )?,
    );
    let mut token = [0; 24];
    SystemRandom::new().fill(&mut token).map_err(|_| "rng")?;
    let code = QrCode::new(format!("AD1|{ip}|{pin}|{}", hex(&token)))?;
    let qr: Vec<u8> = code
        .to_colors()
        .iter()
        .map(|c| u8::from(*c == Color::Dark))
        .collect();
    let mut out = io::stdout().lock();
    let mut input = io::stdin().lock();
    send(&mut out, &qr)?;
    for socket in listener.incoming() {
        let socket = socket?;
        socket.set_nodelay(true)?;
        socket.set_read_timeout(Some(Duration::from_secs(5)))?;
        socket.set_write_timeout(Some(Duration::from_secs(25)))?;
        let mut conn = StreamOwned::new(ServerConnection::new(cfg.clone())?, socket);
        let mut auth = [0; 24];
        if conn.read_exact(&mut auth).is_err() || auth != token {
            continue;
        }

        conn.sock.set_read_timeout(Some(Duration::from_secs(40)))?;
        send(&mut conn, b"AD1")?;
        send(&mut out, b"READY")?;
        loop {
            let req = frame(&mut input)?;
            send(&mut conn, &req)?;
            let res = frame(&mut conn)?;
            send(&mut out, &res)?;
        }
    }
    Ok(())
}
#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn bounds() {
        assert!(frame(&mut &[255u8; 4][..]).is_err());
        assert!(frame(&mut &[0u8; 4][..]).is_err());
    }
    #[test]
    fn roundtrip() {
        let mut data = vec![];
        send(&mut data, b"AD1").unwrap();
        assert_eq!(frame(&mut &data[..]).unwrap(), b"AD1");
    }
}
