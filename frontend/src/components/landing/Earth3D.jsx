import React, { useEffect, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import * as THREE from 'three';

/**
 * Creates an ultra-detailed, photorealistic Earth texture on an offscreen canvas.
 * Blends deep ocean abyssal depths, rich emerald continents, topographical shading,
 * and night-side glowing eco-city clusters.
 */
function createEarthCanvasTexture() {
  const width = 2048;
  const height = 1024;
  const canvas = document.createElement('canvas');
  canvas.width = width;
  canvas.height = height;
  const ctx = canvas.getContext('2d');

  if (!ctx) return null;

  // 1. Deep Ocean Base (Seamless integration with #03140d / #042217)
  const oceanGrad = ctx.createLinearGradient(0, 0, 0, height);
  oceanGrad.addColorStop(0, '#02120b');
  oceanGrad.addColorStop(0.25, '#031c12');
  oceanGrad.addColorStop(0.5, '#042417');
  oceanGrad.addColorStop(0.75, '#031c12');
  oceanGrad.addColorStop(1, '#02120b');
  ctx.fillStyle = oceanGrad;
  ctx.fillRect(0, 0, width, height);

  // Soft atmospheric ocean currents
  ctx.fillStyle = 'rgba(16, 185, 129, 0.03)';
  for (let i = 0; i < 40; i++) {
    const y = Math.random() * height;
    ctx.fillRect(0, y, width, 1 + Math.random() * 2);
  }

  // Equirectangular mapping helper: Lon [-180, 180] -> [0, width], Lat [90, -90] -> [0, height]
  const toX = (lon) => ((lon + 180) / 360) * width;
  const toY = (lat) => ((90 - lat) / 180) * height;

  const drawPoly = (points, fillStyle, strokeStyle) => {
    if (points.length < 3) return;
    ctx.beginPath();
    ctx.moveTo(toX(points[0][0]), toY(points[0][1]));
    for (let i = 1; i < points.length; i++) {
      ctx.lineTo(toX(points[i][0]), toY(points[i][1]));
    }
    ctx.closePath();
    if (fillStyle) {
      ctx.fillStyle = fillStyle;
      ctx.fill();
    }
    if (strokeStyle) {
      ctx.strokeStyle = strokeStyle;
      ctx.lineWidth = 1;
      ctx.stroke();
    }
  };

  // Realistic continent coastlines
  const continents = [
    // North America
    [
      [-168, 71], [-160, 71], [-140, 70], [-125, 70], [-105, 73], [-85, 70], [-70, 62], [-64, 47],
      [-70, 42], [-75, 35], [-80, 25], [-81, 25], [-87, 21], [-90, 15], [-83, 9], [-77, 8],
      [-82, 14], [-97, 19], [-105, 20], [-115, 30], [-122, 37], [-124, 48], [-130, 54],
      [-140, 59], [-150, 60], [-162, 55], [-168, 65]
    ],
    // South America
    [
      [-77, 8], [-73, 11], [-60, 10], [-50, 0], [-35, -5], [-35, -12], [-40, -22], [-48, -28],
      [-53, -33], [-60, -38], [-65, -45], [-68, -55], [-75, -50], [-72, -40], [-71, -30],
      [-77, -15], [-81, -5], [-80, 2], [-77, 8]
    ],
    // Greenland
    [
      [-55, 60], [-40, 60], [-20, 75], [-20, 83], [-35, 83], [-55, 78], [-70, 76], [-55, 60]
    ],
    // Europe & Scandinavia
    [
      [-10, 36], [0, 38], [15, 38], [25, 36], [28, 41], [30, 46], [28, 55], [32, 60],
      [28, 70], [20, 71], [15, 65], [10, 58], [5, 53], [-4, 48], [-9, 43], [-9, 38], [-10, 36]
    ],
    // United Kingdom & Ireland
    [
      [-5, 50], [1, 51], [0, 56], [-3, 58], [-5, 55], [-5, 50]
    ],
    // Africa
    [
      [-17, 15], [-17, 21], [-5, 36], [10, 37], [25, 32], [33, 30], [35, 23], [44, 12],
      [51, 12], [42, 0], [40, -10], [35, -20], [32, -28], [28, -34], [18, -34], [13, -22],
      [10, -10], [9, 4], [0, 5], [-8, 4], [-13, 8], [-17, 15]
    ],
    // Eurasia / Asia
    [
      [32, 60], [45, 65], [60, 70], [80, 73], [105, 77], [130, 73], [155, 72], [170, 67],
      [170, 60], [160, 55], [140, 50], [130, 42], [122, 38], [120, 30], [108, 22], [105, 10],
      [100, 2], [96, 16], [88, 22], [80, 13], [77, 8], [73, 20], [67, 25], [60, 25],
      [52, 25], [48, 30], [40, 38], [35, 42], [32, 50], [32, 60]
    ],
    // India sub-peninsula
    [
      [68, 24], [73, 20], [77, 8], [80, 13], [88, 22], [82, 28], [68, 24]
    ],
    // Japan
    [
      [130, 32], [135, 34], [141, 38], [144, 44], [140, 43], [136, 36], [130, 32]
    ],
    // Australia
    [
      [114, -22], [118, -35], [135, -35], [147, -38], [153, -28], [145, -15], [135, -12],
      [125, -14], [114, -22]
    ],
    // New Zealand
    [
      [167, -45], [175, -37], [178, -38], [172, -44], [167, -45]
    ],
    // Antarctica
    [
      [-180, -75], [180, -75], [180, -90], [-180, -90]
    ],
  ];

  // Draw landmasses with natural organic emerald shading
  continents.forEach((poly) => {
    const landGrad = ctx.createLinearGradient(0, 0, width, height);
    landGrad.addColorStop(0, '#043825');
    landGrad.addColorStop(0.3, '#085036');
    landGrad.addColorStop(0.6, '#0d6b49');
    landGrad.addColorStop(0.85, '#10b981');
    landGrad.addColorStop(1, '#053826');
    drawPoly(poly, landGrad, 'rgba(52, 211, 153, 0.35)');
  });

  // Topographical relief noise
  ctx.fillStyle = 'rgba(52, 211, 153, 0.12)';
  for (let i = 0; i < 3500; i++) {
    const rx = Math.random() * width;
    const ry = Math.random() * height;
    ctx.fillRect(rx, ry, 1.2, 1.2);
  }

  // Glowing sustainability telemetry hubs
  const ecoHubs = [
    [-74, 40.7],  // New York
    [-0.1, 51.5], // London
    [139.7, 35.7],// Tokyo
    [72.8, 19.1], // Mumbai
    [103.8, 1.3], // Singapore
    [151.2, -33.9],// Sydney
    [36.8, -1.3], // Nairobi
    [-46.6, -23.5],// São Paulo
    [13.4, 52.5], // Berlin
    [77.2, 28.6], // New Delhi
    [116.4, 39.9],// Beijing
    [2.3, 48.8],  // Paris
  ];

  ecoHubs.forEach(([lon, lat]) => {
    const x = toX(lon);
    const y = toY(lat);

    const radial = ctx.createRadialGradient(x, y, 0, x, y, 12);
    radial.addColorStop(0, '#6ee7b7');
    radial.addColorStop(0.4, 'rgba(16, 185, 129, 0.7)');
    radial.addColorStop(1, 'rgba(16, 185, 129, 0)');
    ctx.fillStyle = radial;
    ctx.beginPath();
    ctx.arc(x, y, 12, 0, Math.PI * 2);
    ctx.fill();

    ctx.fillStyle = '#ffffff';
    ctx.beginPath();
    ctx.arc(x, y, 1.8, 0, Math.PI * 2);
    ctx.fill();
  });

  // Subtle coordinate grid
  ctx.strokeStyle = 'rgba(16, 185, 129, 0.06)';
  ctx.lineWidth = 0.8;
  for (let lat = -80; lat <= 80; lat += 20) {
    const y = toY(lat);
    ctx.beginPath();
    ctx.moveTo(0, y);
    ctx.lineTo(width, y);
    ctx.stroke();
  }
  for (let lon = -180; lon <= 180; lon += 30) {
    const x = toX(lon);
    ctx.beginPath();
    ctx.moveTo(x, 0);
    ctx.lineTo(x, height);
    ctx.stroke();
  }

  return canvas;
}

/**
 * Creates soft procedural cloud texture
 */
function createCloudTexture() {
  const canvas = document.createElement('canvas');
  canvas.width = 1024;
  canvas.height = 512;
  const ctx = canvas.getContext('2d');
  if (!ctx) return null;

  ctx.fillStyle = 'rgba(0, 0, 0, 0)';
  ctx.fillRect(0, 0, 1024, 512);

  for (let i = 0; i < 75; i++) {
    const x = Math.random() * 1024;
    const y = 60 + Math.random() * 392;
    const rw = 40 + Math.random() * 110;
    const rh = 12 + Math.random() * 30;

    const cloudGrad = ctx.createRadialGradient(x, y, 0, x, y, rw);
    cloudGrad.addColorStop(0, 'rgba(255, 255, 255, 0.22)');
    cloudGrad.addColorStop(0.6, 'rgba(209, 250, 229, 0.08)');
    cloudGrad.addColorStop(1, 'rgba(255, 255, 255, 0)');

    ctx.fillStyle = cloudGrad;
    ctx.beginPath();
    ctx.ellipse(x, y, rw, rh, Math.PI / 18, 0, Math.PI * 2);
    ctx.fill();
  }

  return canvas;
}

const Earth3D = ({ className = '' }) => {
  const { t } = useTranslation();
  const mountRef = useRef(null);
  const [isReady, setIsReady] = useState(false);

  useEffect(() => {
    const container = mountRef.current;
    if (!container) return;

    const prefersReducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)').matches;

    // Dimensions
    let width = container.clientWidth || 450;
    let height = container.clientHeight || 450;

    // 1. Scene, Camera, Renderer
    const scene = new THREE.Scene();

    // Perspective camera positioned with generous margin so Earth (radius 1.35) NEVER clips
    // Field of view 42, camera at (0, 0, 5.2) gives visible height 3.96 units.
    // Max geometry extents: Earth 1.35, Atmosphere 1.48, Torus 1.75.
    // Fits comfortably in frame with ample breathing room on all sides!
    const camera = new THREE.PerspectiveCamera(42, width / height, 0.1, 100);
    camera.position.set(0, 0, 5.2);

    const renderer = new THREE.WebGLRenderer({
      alpha: true,
      antialias: true,
      powerPreference: 'high-performance',
    });
    renderer.setSize(width, height);
    renderer.setPixelRatio(Math.min(window.devicePixelRatio, 2));
    renderer.setClearColor(0x000000, 0); // 100% transparent background
    renderer.toneMapping = THREE.ACESFilmicToneMapping;
    renderer.toneMappingExposure = 1.15;
    container.appendChild(renderer.domElement);

    // 2. Earth Group (axial tilt + smooth floating animation)
    const earthGroup = new THREE.Group();
    earthGroup.rotation.z = (23.5 * Math.PI) / 180;
    scene.add(earthGroup);

    // 3. Globe Mesh (scaled to 1.35 for safe margin)
    const earthCanvas = createEarthCanvasTexture();
    const earthTexture = earthCanvas ? new THREE.CanvasTexture(earthCanvas) : null;
    if (earthTexture) {
      earthTexture.wrapS = THREE.RepeatWrapping;
      earthTexture.wrapT = THREE.ClampToEdgeWrapping;
      earthTexture.generateMipmaps = true;
      earthTexture.minFilter = THREE.LinearMipmapLinearFilter;
    }

    const sphereGeo = new THREE.SphereGeometry(1.35, 64, 64);
    const sphereMat = new THREE.MeshStandardMaterial({
      map: earthTexture,
      roughness: 0.58,
      metalness: 0.12,
    });
    const globe = new THREE.Mesh(sphereGeo, sphereMat);
    earthGroup.add(globe);

    // 4. Cloud Layer
    const cloudCanvas = createCloudTexture();
    const cloudTexture = cloudCanvas ? new THREE.CanvasTexture(cloudCanvas) : null;
    const cloudGeo = new THREE.SphereGeometry(1.37, 48, 48);
    const cloudMat = new THREE.MeshStandardMaterial({
      map: cloudTexture,
      transparent: true,
      opacity: 0.4,
      blending: THREE.AdditiveBlending,
      roughness: 1,
    });
    const cloudMesh = new THREE.Mesh(cloudGeo, cloudMat);
    earthGroup.add(cloudMesh);

    // 5. Smooth Atmospheric Fresnel Glow (blends seamlessly to 0 opacity)
    const atmosphereGeo = new THREE.SphereGeometry(1.48, 64, 64);
    const atmosphereMat = new THREE.ShaderMaterial({
      vertexShader: `
        varying vec3 vNormal;
        void main() {
          vNormal = normalize(normalMatrix * normal);
          gl_Position = projectionMatrix * modelViewMatrix * vec4(position, 1.0);
        }
      `,
      fragmentShader: `
        varying vec3 vNormal;
        void main() {
          float intensity = pow(0.60 - dot(vNormal, vec3(0.0, 0.0, 1.0)), 2.4);
          gl_FragColor = vec4(0.063, 0.725, 0.506, 1.0) * intensity * 1.5;
        }
      `,
      blending: THREE.AdditiveBlending,
      side: THREE.BackSide,
      transparent: true,
    });
    const atmosphereMesh = new THREE.Mesh(atmosphereGeo, atmosphereMat);
    earthGroup.add(atmosphereMesh);

    // 6. Orbital Satellite Ring
    const ringGeo = new THREE.TorusGeometry(1.75, 0.006, 16, 100);
    const ringMat = new THREE.MeshBasicMaterial({
      color: 0x10b981,
      transparent: true,
      opacity: 0.3,
    });
    const ringMesh = new THREE.Mesh(ringGeo, ringMat);
    ringMesh.rotation.x = Math.PI / 2.8;
    ringMesh.rotation.y = Math.PI / 6;
    scene.add(ringMesh);

    // Satellite beacon
    const satGeo = new THREE.SphereGeometry(0.028, 16, 16);
    const satMat = new THREE.MeshBasicMaterial({ color: 0x6ee7b7 });
    const satellite = new THREE.Mesh(satGeo, satMat);
    scene.add(satellite);

    // 7. Soft Halo Particles (180 particles, contained within 1.9 max radius)
    const particleCount = 180;
    const particlePositions = new Float32Array(particleCount * 3);
    for (let i = 0; i < particleCount; i++) {
      const radius = 1.6 + Math.random() * 0.4;
      const theta = Math.random() * Math.PI * 2;
      const phi = Math.acos(Math.random() * 2 - 1);

      particlePositions[i * 3] = radius * Math.sin(phi) * Math.cos(theta);
      particlePositions[i * 3 + 1] = radius * Math.sin(phi) * Math.sin(theta);
      particlePositions[i * 3 + 2] = radius * Math.cos(phi);
    }
    const particleGeo = new THREE.BufferGeometry();
    particleGeo.setAttribute('position', new THREE.BufferAttribute(particlePositions, 3));
    const particleMat = new THREE.PointsMaterial({
      color: 0x34d399,
      size: 0.022,
      transparent: true,
      opacity: 0.5,
      blending: THREE.AdditiveBlending,
    });
    const particlePoints = new THREE.Points(particleGeo, particleMat);
    scene.add(particlePoints);

    // 8. Lights: Directional Sun + Environmental Emerald Ambient
    const sunLight = new THREE.DirectionalLight(0xffffff, 2.5);
    sunLight.position.set(5, 3, 5);
    scene.add(sunLight);

    const emeraldFillLight = new THREE.DirectionalLight(0x10b981, 1.2);
    emeraldFillLight.position.set(-5, -2, -3);
    scene.add(emeraldFillLight);

    const ambientLight = new THREE.AmbientLight(0x03140d, 1.2);
    scene.add(ambientLight);

    // 9. Interactive Drag & Parallax
    let isDragging = false;
    let prevMouseX = 0;
    let prevMouseY = 0;
    let targetRotationY = 0;
    let targetRotationX = 0;

    const handlePointerDown = (e) => {
      isDragging = true;
      prevMouseX = e.clientX;
      prevMouseY = e.clientY;
    };

    const handlePointerMove = (e) => {
      if (isDragging) {
        const deltaX = e.clientX - prevMouseX;
        const deltaY = e.clientY - prevMouseY;
        targetRotationY += deltaX * 0.004;
        targetRotationX += deltaY * 0.004;
        prevMouseX = e.clientX;
        prevMouseY = e.clientY;
      }
    };

    const handlePointerUp = () => {
      isDragging = false;
    };

    const domElement = renderer.domElement;
    domElement.style.cursor = 'grab';
    domElement.style.display = 'block';
    domElement.style.outline = 'none';
    domElement.addEventListener('pointerdown', handlePointerDown);
    window.addEventListener('pointermove', handlePointerMove);
    window.addEventListener('pointerup', handlePointerUp);

    // 10. Animation Loop
    let animationFrameId;
    let clock = new THREE.Clock();

    const animate = () => {
      animationFrameId = requestAnimationFrame(animate);

      const elapsedTime = clock.getElapsedTime();

      if (!prefersReducedMotion) {
        // Slow rotation
        globe.rotation.y += 0.0015;
        cloudMesh.rotation.y += 0.0020;
        particlePoints.rotation.y -= 0.0004;
        ringMesh.rotation.z += 0.0008;

        // Subtle gentle weightless floating
        earthGroup.position.y = Math.sin(elapsedTime * 0.6) * 0.06;

        // Orbit satellite
        const satAngle = elapsedTime * 0.55;
        const rRadius = 1.75;
        satellite.position.x = Math.cos(satAngle) * rRadius;
        satellite.position.y = Math.sin(satAngle) * rRadius * Math.sin(Math.PI / 2.8) + earthGroup.position.y;
        satellite.position.z = Math.sin(satAngle) * rRadius * Math.cos(Math.PI / 2.8);

        // Apply interactive drag damping
        earthGroup.rotation.y += (targetRotationY - earthGroup.rotation.y) * 0.05;
        earthGroup.rotation.x += (targetRotationX - earthGroup.rotation.x) * 0.05;
      }

      renderer.render(scene, camera);
    };

    animate();
    setIsReady(true);

    // 11. Responsive Resize
    const handleResize = () => {
      if (!container) return;
      const newWidth = container.clientWidth || 450;
      const newHeight = container.clientHeight || 450;
      camera.aspect = newWidth / newHeight;
      camera.updateProjectionMatrix();
      renderer.setSize(newWidth, newHeight);
    };

    const resizeObserver = new ResizeObserver(handleResize);
    resizeObserver.observe(container);

    // 12. Cleanup
    return () => {
      cancelAnimationFrame(animationFrameId);
      resizeObserver.disconnect();
      domElement.removeEventListener('pointerdown', handlePointerDown);
      window.removeEventListener('pointermove', handlePointerMove);
      window.removeEventListener('pointerup', handlePointerUp);

      if (container.contains(domElement)) {
        container.removeChild(domElement);
      }

      sphereGeo.dispose();
      sphereMat.dispose();
      cloudGeo.dispose();
      cloudMat.dispose();
      atmosphereGeo.dispose();
      atmosphereMat.dispose();
      ringGeo.dispose();
      ringMat.dispose();
      satGeo.dispose();
      satMat.dispose();
      particleGeo.dispose();
      particleMat.dispose();
      if (earthTexture) earthTexture.dispose();
      if (cloudTexture) cloudTexture.dispose();
      renderer.dispose();
    };
  }, []);

  return (
    <div
      ref={mountRef}
      className={`relative w-full h-full flex items-center justify-center overflow-visible select-none ${className}`}
      style={{ touchAction: 'none' }}
      aria-label={t('landing.aria.earth3d')}
    >
      {/* Soft radial environmental glow behind Earth blending smoothly into the background */}
      <div className="absolute inset-4 -z-10 rounded-full bg-[radial-gradient(circle_at_50%_50%,rgba(16,185,129,0.18),transparent_68%)] filter blur-2xl pointer-events-none" />

      {!isReady && (
        <div className="absolute inset-0 flex items-center justify-center">
          <div className="w-12 h-12 rounded-full border-2 border-emerald-500/30 border-t-emerald-400 animate-spin" />
        </div>
      )}
    </div>
  );
};

export default Earth3D;
