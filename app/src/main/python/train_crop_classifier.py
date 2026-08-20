#!/usr/bin/env python3
"""
Crop Classifier Training Script

Trains a 14-class crop classifier using the PlantVillage 38-class dataset.
Maps the 38 disease classes to 14 crop categories.

Usage:
    python train_crop_classifier.py --data_dir /path/to/plantvillage --output_dir ./output

The script expects PlantVillage dataset organized as:
    data_dir/
        Apple___Apple_scab/
        Apple___Black_rot/
        ...
        Tomato___healthy/
"""

import os
import argparse
import numpy as np
import tensorflow as tf
from tensorflow.keras import layers, models, optimizers, callbacks
from tensorflow.keras.applications import MobileNetV2
from sklearn.metrics import classification_report
import json
import shutil
from pathlib import Path
import random


def derive_crop_mapping(data_dir):
    """
    Derive crop classes and disease-to-crop mapping from dataset folder names.
    Folder format: CropName___DiseaseName (e.g., Apple___Apple_scab, Pepper,_bell___Bacterial_spot)
    """
    if not os.path.exists(data_dir):
        raise ValueError(f"Data directory does not exist: {data_dir}")

    disease_folders = [f for f in os.listdir(data_dir)
                       if os.path.isdir(os.path.join(data_dir, f)) and not f.startswith('.')]

    if not disease_folders:
        raise ValueError(f"No disease folders found in {data_dir}")

    crop_to_diseases = {}
    for folder in disease_folders:
        if "___" not in folder:
            print(f"Warning: Skipping folder with unexpected format: {folder}")
            continue
        crop_part = folder.split("___")[0]
        # Normalize crop name: replace underscores with spaces for display, but keep original for matching
        crop_name = crop_part.replace("_", " ")
        if crop_name not in crop_to_diseases:
            crop_to_diseases[crop_name] = []
        crop_to_diseases[crop_name].append(folder)

    crop_classes = sorted(crop_to_diseases.keys())
    print(f"Derived {len(crop_classes)} crop classes from dataset:")
    for crop in crop_classes:
        print(f"  {crop}: {len(crop_to_diseases[crop])} disease classes")

    # Build disease-to-crop mapping
    disease_to_crop = {}
    for crop, diseases in crop_to_diseases.items():
        for disease in diseases:
            disease_to_crop[disease] = crop

    return crop_classes, disease_to_crop, crop_to_diseases


def create_train_val_split(data_dir, crop_to_diseases, val_ratio=0.2, seed=42):
    """
    Create train/validation split at the IMAGE-FILE level within each disease folder.
    Every disease folder contributes images to BOTH train and val.
    Every crop is guaranteed to appear in both splits.
    No image is duplicated between train and val.
    """
    rng = np.random.RandomState(seed)

    train_samples = []
    val_samples = []

    for crop, diseases in crop_to_diseases.items():
        for folder in diseases:
            folder_path = os.path.join(data_dir, folder)
            crop_name = folder.split("___")[0].replace("_", " ")

            all_images = [
                os.path.join(folder_path, fname)
                for fname in os.listdir(folder_path)
                if fname.lower().endswith(('.jpg', '.jpeg', '.png', '.bmp'))
            ]

            if not all_images:
                continue

            rng.shuffle(all_images)
            n_val = max(1, int(len(all_images) * val_ratio))
            for img_path in all_images[:n_val]:
                val_samples.append(img_path)
            for img_path in all_images[n_val:]:
                train_samples.append(img_path)

    rng.shuffle(train_samples)
    rng.shuffle(val_samples)

    train_crops = set(os.path.basename(p).rsplit("___", 1)[0].replace("_", " ")
                      for p in train_samples)
    val_crops = set(os.path.basename(p).rsplit("___", 1)[0].replace("_", " ")
                    for p in val_samples)

    print(f"Train images: {len(train_samples)}, Val images: {len(val_samples)}")
    print(f"Train crops ({len(train_crops)}): {sorted(train_crops)}")
    print(f"Val crops ({len(val_crops)}): {sorted(val_crops)}")

    return train_samples, val_samples


def build_crop_classifier(input_shape=(224, 224, 3), num_classes=14, dropout_rate=0.3):
    """Build crop classifier based on MobileNetV2 backbone."""
    base_model = MobileNetV2(
        weights='imagenet',
        include_top=False,
        input_shape=input_shape
    )
    base_model.trainable = False

    inputs = tf.keras.Input(shape=input_shape)
    x = base_model(inputs, training=False)
    x = layers.GlobalAveragePooling2D()(x)
    x = layers.Dropout(dropout_rate)(x)
    x = layers.Dense(256, activation='relu')(x)
    x = layers.Dropout(dropout_rate)(x)
    outputs = layers.Dense(num_classes, activation='softmax')(x)

    model = models.Model(inputs, outputs)
    return model, base_model


def augment_image(image):
    """Apply TF-only augmentation (training only)."""
    image = tf.image.random_flip_left_right(image)
    image = tf.image.random_brightness(image, 0.2)
    image = tf.image.random_contrast(image, 0.8, 1.2)
    image = tf.image.random_saturation(image, 0.8, 1.2)
    image = tf.clip_by_value(image, 0.0, 1.0)
    return image


def load_and_preprocess(img_path, crop_idx, num_classes, augment=False):
    """Read image from disk, decode, resize, normalize, optionally augment."""
    raw = tf.io.read_file(img_path)
    img = tf.image.decode_image(raw, channels=3, expand_animations=False)
    img = tf.image.resize(img, [224, 224])
    img = tf.cast(img, tf.float32) / 255.0
    if augment:
        img = augment_image(img)
    label = tf.one_hot(crop_idx, num_classes, dtype=tf.float32)
    return img, label


def build_tf_dataset(samples_indexed, num_classes, batch_size, augment, shuffle, seed=42):
    """
    Build a tf.data.Dataset from (image_path, crop_index) pairs.
    No Python generators, no PIL, no ImageDataGenerator.
    """
    paths = [s[0] for s in samples_indexed]
    labels = [s[1] for s in samples_indexed]

    ds = tf.data.Dataset.from_tensor_slices((paths, labels))

    def _load(path, label):
        return load_and_preprocess(path, label, num_classes, augment=augment)

    ds = ds.map(_load, num_parallel_calls=tf.data.AUTOTUNE)

    if shuffle:
        ds = ds.shuffle(buffer_size=min(len(paths), 10000), seed=seed)

    ds = ds.batch(batch_size)
    ds = ds.cache()
    ds = ds.prefetch(tf.data.AUTOTUNE)
    return ds


def train_crop_classifier(
    data_dir,
    output_dir,
    epochs=5,
    batch_size=32,
    img_size=(224, 224),
    learning_rate=1e-3,
    fine_tune_epochs=3,
    fine_tune_lr=1e-5,
    val_ratio=0.2
):
    """Train the crop classifier with proper train/val split."""
    os.makedirs(output_dir, exist_ok=True)

    # Derive crop classes and mapping from dataset
    crop_classes, disease_to_crop, crop_to_diseases = derive_crop_mapping(data_dir)
    num_crops = len(crop_classes)
    crop_to_idx = {crop: i for i, crop in enumerate(crop_classes)}

    print(f"\nCrop classes ({num_crops}): {crop_classes}")

    # Create train/val split at file level (every crop in both splits)
    train_samples, val_samples = create_train_val_split(data_dir, crop_to_diseases, val_ratio=val_ratio)

    # Attach crop index to each sample path
    train_samples_indexed = []
    for img_path in train_samples:
        folder_name = os.path.basename(os.path.dirname(img_path))
        crop_name = folder_name.split("___")[0].replace("_", " ")
        train_samples_indexed.append((img_path, crop_to_idx[crop_name]))

    val_samples_indexed = []
    for img_path in val_samples:
        folder_name = os.path.basename(os.path.dirname(img_path))
        crop_name = folder_name.split("___")[0].replace("_", " ")
        val_samples_indexed.append((img_path, crop_to_idx[crop_name]))

    print(f"\nTrain samples: {len(train_samples_indexed)}")
    print(f"Validation samples: {len(val_samples_indexed)}")

    # Print crop counts
    train_crop_counts = {}
    for _, cidx in train_samples_indexed:
        cname = crop_classes[cidx]
        train_crop_counts[cname] = train_crop_counts.get(cname, 0) + 1
    val_crop_counts = {}
    for _, cidx in val_samples_indexed:
        cname = crop_classes[cidx]
        val_crop_counts[cname] = val_crop_counts.get(cname, 0) + 1

    print("\nTrain crop counts:")
    for crop in crop_classes:
        print(f"  {crop}: {train_crop_counts.get(crop, 0)}")

    print("\nValidation crop counts:")
    for crop in crop_classes:
        print(f"  {crop}: {val_crop_counts.get(crop, 0)}")

    # Assertions
    train_crops_set = set(crop_classes[i] for _, i in train_samples_indexed)
    val_crops_set = set(crop_classes[i] for _, i in val_samples_indexed)
    assert train_crops_set == set(crop_classes), \
        f"Missing crops in TRAIN: {set(crop_classes) - train_crops_set}"
    assert val_crops_set == set(crop_classes), \
        f"Missing crops in VAL: {set(crop_classes) - val_crops_set}"

    train_paths = set(p for p, _ in train_samples_indexed)
    val_paths = set(p for p, _ in val_samples_indexed)
    overlap = train_paths & val_paths
    assert len(overlap) == 0, f"Image leakage detected: {len(overlap)} images in both splits"

    for _, cidx in train_samples_indexed + val_samples_indexed:
        assert 0 <= cidx < num_crops, f"Invalid crop index {cidx}"

    print(f"\n✓ All {num_crops} crops present in both train and val")
    print(f"✓ No image leakage between train and val")
    print(f"✓ All crop indices valid (0-{num_crops - 1})")

    # Build tf.data datasets
    train_ds = build_tf_dataset(
        train_samples_indexed, num_crops, batch_size,
        augment=True, shuffle=True, seed=42,
    )
    val_ds = build_tf_dataset(
        val_samples_indexed, num_crops, batch_size,
        augment=False, shuffle=False, seed=42,
    )

    # Sanity test before training
    print("\n=== Sanity Test ===")
    for x_batch, y_batch in train_ds.take(1):
        print(f"Train batch X: shape={x_batch.shape}, dtype={x_batch.dtype}")
        print(f"Train batch Y: shape={y_batch.shape}, dtype={y_batch.dtype}")
        assert x_batch.shape[1:] == (224, 224, 3), f"Wrong X shape: {x_batch.shape}"
        assert y_batch.shape[1] == num_crops, f"Wrong Y width: {y_batch.shape[1]}"
        assert x_batch.dtype == tf.float32, f"Wrong X dtype: {x_batch.dtype}"
        assert y_batch.dtype == tf.float32, f"Wrong Y dtype: {y_batch.dtype}"
        assert tf.reduce_all(tf.abs(tf.reduce_sum(y_batch, axis=1) - 1.0) < 1e-5), \
            "Y rows do not sum to 1"
    print("✓ Train batch sanity OK")

    for x_batch_v, y_batch_v in val_ds.take(1):
        print(f"Val batch X: shape={x_batch_v.shape}, dtype={x_batch_v.dtype}")
        print(f"Val batch Y: shape={y_batch_v.shape}, dtype={y_batch_v.dtype}")
        assert x_batch_v.shape[1:] == (224, 224, 3)
        assert y_batch_v.shape[1] == num_crops
        assert x_batch_v.dtype == tf.float32
        assert y_batch_v.dtype == tf.float32
        assert tf.reduce_all(tf.abs(tf.reduce_sum(y_batch_v, axis=1) - 1.0) < 1e-5)
    print("✓ Val batch sanity OK")

    model, base_model = build_crop_classifier(input_shape=(*img_size, 3), num_classes=num_crops)

    model.compile(
        optimizer=optimizers.Adam(learning_rate=learning_rate),
        loss='categorical_crossentropy',
        metrics=['accuracy', tf.keras.metrics.TopKCategoricalAccuracy(k=3, name='top3_acc')]
    )

    model.summary()

    checkpoint_path = os.path.join(output_dir, 'crop_classifier_best.keras')
    callbacks_list = [
        callbacks.ModelCheckpoint(
            checkpoint_path,
            monitor='val_accuracy',
            save_best_only=True,
            mode='max',
            verbose=1
        ),
        callbacks.EarlyStopping(
            monitor='val_accuracy',
            patience=10,
            restore_best_weights=True,
            mode='max',
            verbose=1
        ),
        callbacks.ReduceLROnPlateau(
            monitor='val_loss',
            factor=0.5,
            patience=5,
            min_lr=1e-7,
            verbose=1
        ),
        callbacks.CSVLogger(os.path.join(output_dir, 'training_log.csv'))
    ]

    print("\n=== Phase 1: Training classifier head (base frozen) ===")
    history = model.fit(
        train_ds,
        validation_data=val_ds,
        epochs=epochs,
        callbacks=callbacks_list,
        verbose=1
    )

    # Fine-tuning
    print("\n=== Phase 2: Fine-tuning (unfreezing base) ===")
    base_model.trainable = True
    for layer in base_model.layers[:-30]:
        layer.trainable = False

    model.compile(
        optimizer=optimizers.Adam(learning_rate=fine_tune_lr),
        loss='categorical_crossentropy',
        metrics=['accuracy', tf.keras.metrics.TopKCategoricalAccuracy(k=3, name='top3_acc')]
    )

    fine_tune_callbacks = [
        callbacks.ModelCheckpoint(
            checkpoint_path,
            monitor='val_accuracy',
            save_best_only=True,
            mode='max',
            verbose=1
        ),
        callbacks.EarlyStopping(
            monitor='val_accuracy',
            patience=8,
            restore_best_weights=True,
            mode='max',
            verbose=1
        ),
        callbacks.ReduceLROnPlateau(
            monitor='val_loss',
            factor=0.5,
            patience=4,
            min_lr=1e-8,
            verbose=1
        ),
        callbacks.CSVLogger(os.path.join(output_dir, 'training_log_finetune.csv'))
    ]

    history_fine = model.fit(
        train_ds,
        validation_data=val_ds,
        epochs=fine_tune_epochs,
        callbacks=fine_tune_callbacks,
        verbose=1
    )

    # Load best model
    model.load_weights(checkpoint_path)

    # Evaluate
    print("\n=== Final Evaluation ===")
    val_loss, val_acc, val_top3 = model.evaluate(val_ds, verbose=1)
    print(f"Validation Loss: {val_loss:.4f}")
    print(f"Validation Accuracy: {val_acc:.4f}")
    print(f"Validation Top-3 Accuracy: {val_top3:.4f}")

    # Detailed classification report
    print("\n=== Classification Report ===")
    y_true = []
    y_pred = []
    for x_batch, y_batch in val_ds:
        preds = model.predict(x_batch, verbose=0)
        y_true.extend(np.argmax(y_batch.numpy(), axis=1))
        y_pred.extend(np.argmax(preds, axis=1))
        if len(y_true) >= len(val_samples_indexed):
            break

    print(classification_report(y_true, y_pred, target_names=crop_classes))

    # Save final model in Keras format
    final_model_path = os.path.join(output_dir, 'crop_classifier_final.keras')
    model.save(final_model_path)
    print(f"\nSaved Keras model to {final_model_path}")

    # Convert to TFLite
    print("\n=== Converting to TFLite ===")
    converter = tf.lite.TFLiteConverter.from_keras_model(model)
    converter.optimizations = [tf.lite.Optimize.DEFAULT]
    converter.target_spec.supported_types = [tf.float16]

    tflite_model = converter.convert()
    tflite_path = os.path.join(output_dir, 'crop_classifier.tflite')
    with open(tflite_path, 'wb') as f:
        f.write(tflite_model)
    print(f"Saved TFLite model (float16) to {tflite_path}")
    print(f"TFLite model size: {len(tflite_model) / 1024 / 1024:.2f} MB")

    # Also save full precision version
    converter_fp32 = tf.lite.TFLiteConverter.from_keras_model(model)
    tflite_fp32 = converter_fp32.convert()
    tflite_fp32_path = os.path.join(output_dir, 'crop_classifier_fp32.tflite')
    with open(tflite_fp32_path, 'wb') as f:
        f.write(tflite_fp32)
    print(f"Saved TFLite model (fp32) to {tflite_fp32_path}")

    # Save labels file (crop classes in same order as model output)
    labels_path = os.path.join(output_dir, 'crop_labels.txt')
    with open(labels_path, 'w') as f:
        for crop in crop_classes:
            f.write(f"{crop}\n")
    print(f"Saved labels to {labels_path}")

    # Save disease-to-crop mapping for reference
    mapping_path = os.path.join(output_dir, 'disease_to_crop_mapping.json')
    with open(mapping_path, 'w') as f:
        json.dump(disease_to_crop, f, indent=2)
    print(f"Saved disease-to-crop mapping to {mapping_path}")

    # Save training history
    history_dict = {
        'phase1': {k: [float(v) for v in vals] for k, vals in history.history.items()},
        'phase2': {k: [float(v) for v in vals] for k, vals in history_fine.history.items()}
    }
    history_path = os.path.join(output_dir, 'training_history.json')
    with open(history_path, 'w') as f:
        json.dump(history_dict, f, indent=2)

    # Save crop-to-diseases mapping
    crop_diseases_path = os.path.join(output_dir, 'crop_to_diseases.json')
    with open(crop_diseases_path, 'w') as f:
        json.dump({k: v for k, v in crop_to_diseases.items()}, f, indent=2)

    print(f"\n=== Training Complete ===")
    print(f"Output directory: {output_dir}")
    print(f"Files created:")
    print(f"  - crop_classifier.tflite (float16, for mobile)")
    print(f"  - crop_classifier_fp32.tflite (full precision)")
    print(f"  - crop_classifier_final.keras (Keras format)")
    print(f"  - crop_labels.txt ({num_crops} crop classes, derived from dataset)")
    print(f"  - disease_to_crop_mapping.json (38->N mapping)")
    print(f"  - crop_to_diseases.json (crop -> list of disease folders)")
    print(f"  - training_history.json")

    return model, history, history_fine, crop_classes, disease_to_crop


EXPECTED_38_CLASSES = [
    "Apple___Apple_scab",
    "Apple___Black_rot",
    "Apple___Cedar_apple_rust",
    "Apple___healthy",
    "Blueberry___healthy",
    "Cherry___Powdery_mildew",
    "Cherry___healthy",
    "Corn___Cercospora_leaf_spot Gray_leaf_spot",
    "Corn___Common_rust",
    "Corn___Northern_Leaf_Blight",
    "Corn___healthy",
    "Grape___Black_rot",
    "Grape___Esca_(Black_Measles)",
    "Grape___Leaf_blight_(Isariopsis_Leaf_Spot)",
    "Grape___healthy",
    "Orange___Haunglongbing_(Citrus_greening)",
    "Peach___Bacterial_spot",
    "Peach___healthy",
    "Pepper,_bell___Bacterial_spot",
    "Pepper,_bell___healthy",
    "Potato___Early_blight",
    "Potato___Late_blight",
    "Potato___healthy",
    "Raspberry___healthy",
    "Soybean___healthy",
    "Squash___Powdery_mildew",
    "Strawberry___Leaf_scorch",
    "Strawberry___healthy",
    "Tomato___Bacterial_spot",
    "Tomato___Early_blight",
    "Tomato___Late_blight",
    "Tomato___Leaf_Mold",
    "Tomato___Septoria_leaf_spot",
    "Tomato___Spider_mites Two-spotted_spider_mite",
    "Tomato___Target_Spot",
    "Tomato___Tomato_Yellow_Leaf_Curl_Virus",
    "Tomato___Tomato_mosaic_virus",
    "Tomato___healthy",
]


def verify_plantvillage_dataset(data_dir):
    """Verify that the dataset contains all 38 expected classes."""
    if not os.path.exists(data_dir):
        return False, "Dataset directory does not exist"

    found_folders = [f for f in os.listdir(data_dir)
                     if os.path.isdir(os.path.join(data_dir, f)) and not f.startswith('.')]

    missing = set(EXPECTED_38_CLASSES) - set(found_folders)
    extra = set(found_folders) - set(EXPECTED_38_CLASSES)

    if missing:
        return False, f"Missing {len(missing)} expected classes: {sorted(missing)}"
    if extra:
        print(f"Warning: Found {len(extra)} unexpected folders: {sorted(extra)}")

    total_images = 0
    for folder in EXPECTED_38_CLASSES:
        folder_path = os.path.join(data_dir, folder)
        images = [f for f in os.listdir(folder_path)
                  if f.lower().endswith(('.jpg', '.jpeg', '.png', '.bmp'))]
        total_images += len(images)
        if len(images) == 0:
            return False, f"Class '{folder}' has 0 images"

    print(f"✓ Dataset verified: 38/38 classes present, {total_images} total images")
    return True, "OK"


# Mapping from HF dataset class names to expected class names (from plant_labels.txt)
HF_TO_EXPECTED_CLASS = {
    "Cherry_(including_sour)___Powdery_mildew": "Cherry___Powdery_mildew",
    "Cherry_(including_sour)___healthy": "Cherry___healthy",
    "Corn_(maize)___Cercospora_leaf_spot Gray_leaf_spot": "Corn___Cercospora_leaf_spot Gray_leaf_spot",
    "Corn_(maize)___Common_rust_": "Corn___Common_rust",
    "Corn_(maize)___Northern_Leaf_Blight": "Corn___Northern_Leaf_Blight",
    "Corn_(maize)___healthy": "Corn___healthy",
}


def download_plantvillage(data_dir):
    """
    Download PlantVillage dataset directly from Hugging Face Hub.
    Uses the official data.zip from mohanty/PlantVillage repository.
    Maps HF class names to expected format and verifies against plant_labels.txt.
    """
    import urllib.request
    import zipfile
    import tempfile

    # Official HF Hub resolve URL for the data.zip
    DATA_ZIP_URL = "https://huggingface.co/datasets/mohanty/PlantVillage/resolve/main/data.zip"

    if os.path.exists(data_dir) and len(os.listdir(data_dir)) > 0:
        valid, msg = verify_plantvillage_dataset(data_dir)
        if valid:
            print(f"Dataset already exists and verified at {data_dir}")
            return
        else:
            print(f"Existing dataset failed verification: {msg}")
            print("Re-downloading...")
            shutil.rmtree(data_dir)

    print(f"Downloading PlantVillage dataset from Hugging Face Hub...")
    print(f"Source: {DATA_ZIP_URL}")
    print("This will download ~828 MB. Please wait...")

    os.makedirs(data_dir, exist_ok=True)

    # Download to a temporary file first
    with tempfile.NamedTemporaryFile(suffix='.zip', delete=False) as tmp_file:
        zip_path = tmp_file.name

    try:
        # Download with progress
        def progress_hook(block_num, block_size, total_size):
            if total_size > 0:
                percent = min(100, (block_num * block_size * 100) // total_size)
                if block_num % 50 == 0:
                    print(f"  Download progress: {percent}% ({block_num * block_size // 1024 // 1024} MB / {total_size // 1024 // 1024} MB)")

        urllib.request.urlretrieve(DATA_ZIP_URL, zip_path, reporthook=progress_hook)
        print(f"\nDownloaded {os.path.getsize(zip_path) / 1024 / 1024:.1f} MB")

        print("Extracting...")
        with zipfile.ZipFile(zip_path, 'r') as zip_ref:
            zip_ref.extractall(data_dir)

        # The zip extracts to a structure like: raw/color/<class>/<images>
        # Find the extracted color directory
        extracted_root = data_dir
        raw_color_dir = os.path.join(data_dir, 'raw', 'color')
        if os.path.exists(raw_color_dir):
            extracted_root = raw_color_dir
            print(f"Found extracted data at: {raw_color_dir}")

        # Now reorganize: map HF class names to expected names
        print("Reorganizing folders to expected class names...")
        hf_classes = [d for d in os.listdir(extracted_root)
                      if os.path.isdir(os.path.join(extracted_root, d)) and not d.startswith('.')]

        print(f"Found {len(hf_classes)} class folders in downloaded data")

        for hf_class in hf_classes:
            expected_class = HF_TO_EXPECTED_CLASS.get(hf_class, hf_class)
            src = os.path.join(extracted_root, hf_class)
            dst = os.path.join(data_dir, expected_class)

            if src != dst:
                if os.path.exists(dst):
                    # Merge: move all files from src to dst
                    for fname in os.listdir(src):
                        shutil.move(os.path.join(src, fname), os.path.join(dst, fname))
                    shutil.rmtree(src)
                else:
                    shutil.move(src, dst)
                print(f"  Renamed: {hf_class} -> {expected_class}")
            else:
                # Move to data_dir if extracted to subdirectory
                if extracted_root != data_dir:
                    shutil.move(src, dst)

        # Clean up any remaining raw/color or raw/ directories
        for cleanup_dir in ['raw', 'raw/color', 'raw/grayscale', 'raw/segmented']:
            full_path = os.path.join(data_dir, cleanup_dir)
            if os.path.exists(full_path):
                shutil.rmtree(full_path)

        # Verify the saved dataset
        valid, msg = verify_plantvillage_dataset(data_dir)
        if not valid:
            raise RuntimeError(f"Downloaded dataset failed verification: {msg}")

        # Count total images
        total_images = 0
        for folder in EXPECTED_38_CLASSES:
            folder_path = os.path.join(data_dir, folder)
            images = [f for f in os.listdir(folder_path)
                      if f.lower().endswith(('.jpg', '.jpeg', '.png', '.bmp'))]
            total_images += len(images)

        print(f"\n✓ PlantVillage dataset downloaded and verified successfully!")
        print(f"  Classes: 38/38")
        print(f"  Total images: {total_images}")
        print(f"  Location: {data_dir}")

    except Exception as e:
        # Clean up on failure
        if os.path.exists(zip_path):
            os.remove(zip_path)
        if os.path.exists(data_dir):
            shutil.rmtree(data_dir)
        raise RuntimeError(f"Failed to download/extract PlantVillage dataset: {e}")

    finally:
        if os.path.exists(zip_path):
            os.remove(zip_path)


def main():
    parser = argparse.ArgumentParser(description="Train crop classifier from PlantVillage dataset (auto-derived crop classes)")
    parser.add_argument('--data_dir', type=str, default='./plantvillage_data',
                        help='Path to PlantVillage dataset directory')
    parser.add_argument('--output_dir', type=str, default='./crop_classifier_output',
                        help='Output directory for trained model')
    parser.add_argument('--epochs', type=int, default=5, help='Initial training epochs')
    parser.add_argument('--fine_tune_epochs', type=int, default=3, help='Fine-tuning epochs')
    parser.add_argument('--batch_size', type=int, default=32, help='Batch size')
    parser.add_argument('--img_size', type=int, default=224, help='Image size')
    parser.add_argument('--lr', type=float, default=1e-3, help='Initial learning rate')
    parser.add_argument('--fine_tune_lr', type=float, default=1e-5, help='Fine-tuning learning rate')
    parser.add_argument('--val_ratio', type=float, default=0.2, help='Validation split ratio (per crop)')
    parser.add_argument('--download', action='store_true', help='Download PlantVillage dataset')

    args = parser.parse_args()

    if args.download:
        download_plantvillage(args.data_dir)

    if not os.path.exists(args.data_dir):
        print(f"Error: Data directory {args.data_dir} does not exist.")
        print("Use --download to download the PlantVillage dataset, or provide --data_dir.")
        return 1

    train_crop_classifier(
        data_dir=args.data_dir,
        output_dir=args.output_dir,
        epochs=args.epochs,
        fine_tune_epochs=args.fine_tune_epochs,
        batch_size=args.batch_size,
        img_size=(args.img_size, args.img_size),
        learning_rate=args.lr,
        fine_tune_lr=args.fine_tune_lr,
        val_ratio=args.val_ratio
    )

    return 0


if __name__ == '__main__':
    exit(main())